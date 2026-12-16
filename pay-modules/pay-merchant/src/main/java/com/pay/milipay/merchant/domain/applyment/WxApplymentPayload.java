package com.pay.milipay.merchant.domain.applyment;

import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * P1-9 / W18：把平台现有表数据映射为微信特约商户进件 {@code /v3/applyment4sub/applyment/}
 * 的 biz 结构（business_code + 主体资料 / 经营资料 / 结算账户组）。
 *
 * <p><b>映射来源只取当前表实际存在的字段，缺的不编造</b>：证件、联系人、门店等
 * 资料组取自 {@code applyment} 的 v18 资料列（S04 补列）；运营未补录的组保持留空。</p>
 *
 * <p>敏感字段（户名、账号）不进普通字段：登记为 {@code 组.字段} 点路径键，由
 * {@code WxApplymentApi} 按微信支付公钥 RSA-OAEP 加密后写入嵌套组（N3 未核实项沿用
 * 现有加密实现，联调确认）。</p>
 *
 * <p>结算账户组取自 {@code settlement_account} 的 <b>EFFECTIVE</b> 记录（F09：
 * 户名一致性 → 双人复核 → T+1 生效后的结果）；无生效账户时该组整体留空，
 * 渠道侧资料须先走验真流程补齐。</p>
 */
public final class WxApplymentPayload {

    private WxApplymentPayload() {
    }

    /** W18 biz 提交载荷：fields 为嵌套结构（值可为 Map），sensitiveFields 为点路径敏感字段。 */
    public record WxApplymentBiz(Map<String, Object> fields, Map<String, String> sensitiveFields) {
    }

    /**
     * 以平台现有数据组装 W18 biz 结构。
     *
     * @param po     进件单（business_code 必有，createApplyment 已生成）
     * @param mch    商户档案（主体名称来源）；可为 null（mch_no 未落档案的旧单）
     * @param settle 当前主体的生效结算账户；可为 null
     * @param cipher 业务密文解密器；为 null 或解密失败时结算账户组整体留空
     */
    public static WxApplymentBiz build(ApplymentPO po, MchProfilePO mch,
                                       SettlementAccountPO settle, SecretCipher cipher) {
        Map<String, Object> fields = new LinkedHashMap<>();
        Map<String, String> sensitive = new LinkedHashMap<>();

        // W18 必填：business_code（驳回重提沿用同一编号，P-D3 已生成）
        if (notBlank(po.businessCode)) {
            fields.put("business_code", po.businessCode);
        } else if (notBlank(po.applyNo)) {
            fields.put("business_code", po.applyNo);
        }

        // 主体资料组：特约商户名称（W18 merchant_name，取商户档案名称）
        // 经营资料组：商户简称（W18 merchant_shortname）；先用主体名称占位，
        // 品牌简称字段平台暂无来源，需运营补录后替换。
        if (mch != null && notBlank(mch.mchName)) {
            fields.put("merchant_name", mch.mchName);
            fields.put("merchant_shortname", mch.mchName);
        }

        // S04 / v18：主体类型 + 法人证件组（数据来自 applyment 资料列；缺值留空不编造）
        if (notBlank(po.organizationType)) {
            fields.put("organization_type", po.organizationType);
        }
        Map<String, Object> idDoc = new LinkedHashMap<>();
        if (notBlank(po.idDocType)) {
            idDoc.put("id_doc_type", po.idDocType);
        }
        String idNumber = decryptQuietly(cipher, po.tenantId, po.idDocNumberCipher);
        if (notBlank(idNumber)) {
            // 敏感字段走点路径，由适配器按渠道公钥加密后并入嵌套组
            sensitive.put("id_doc_info.id_doc_number", idNumber);
        }
        if (po.idDocValidFrom != null && po.idDocValidTo != null) {
            idDoc.put("id_doc_valid_time", Map.of(
                    "from", po.idDocValidFrom.toLocalDate().toString(),
                    "to", po.idDocValidTo.toLocalDate().toString()));
        }
        String idCopy = decryptQuietly(cipher, po.tenantId, po.idDocMediaCipher);
        if (notBlank(idCopy)) {
            idDoc.put("id_doc_copy", idCopy);
        }
        if (!idDoc.isEmpty()) {
            fields.put("id_doc_info", idDoc);
        }

        // 联系人组（W18 contact_info）：敏感字段走点路径
        Map<String, Object> contact = new LinkedHashMap<>();
        if (notBlank(po.contactName)) {
            contact.put("contact_name", po.contactName);
        }
        String contactPhone = decryptQuietly(cipher, po.tenantId, po.contactPhoneCipher);
        if (notBlank(contactPhone)) {
            sensitive.put("contact_info.mobile", contactPhone);
        }
        String contactEmail = decryptQuietly(cipher, po.tenantId, po.contactEmailCipher);
        if (notBlank(contactEmail)) {
            sensitive.put("contact_info.email", contactEmail);
        }
        if (notBlank(po.servicePhone)) {
            // 客服电话非个人敏感信息，明文进普通字段
            contact.put("service_phone", po.servicePhone);
        }
        if (!contact.isEmpty()) {
            fields.put("contact_info", contact);
        }

        // 门店组（W18 store_info）：地址/影像来自 applyment 资料列
        Map<String, Object> store = new LinkedHashMap<>();
        if (notBlank(po.storeName)) {
            store.put("store_name", po.storeName);
        }
        if (notBlank(po.storeAddress)) {
            store.put("store_address", po.storeAddress);
        }
        String storeMedia = decryptQuietly(cipher, po.tenantId, po.storeMediaCipher);
        if (notBlank(storeMedia)) {
            store.put("store_media_id", storeMedia);
        }
        if (!store.isEmpty()) {
            fields.put("store_info", store);
        }

        // 结算账户组（W18 bank_account_info）：仅当主体存在 EFFECTIVE 结算账户时填充。
        // bank_address_code / bank_branch_id / bank_account_type 取 applyment 资料列
        // （租户库 v18）；缺值时结构留空不编造，bank_account_type 仅在无资料列时
        // 按"户名=主体名称（F09 户名一致性）"推定对公账户（联调确认，不视为已定稿）。
        if (settle != null && cipher != null && "EFFECTIVE".equals(settle.status)
                && po.mchNo != null && po.mchNo.equals(settle.ownerNo)) {
            String accountName = decryptQuietly(cipher, po.tenantId, settle.accountNameCipher);
            String accountNumber = decryptQuietly(cipher, po.tenantId, settle.accountNoCipher);
            if (notBlank(accountName) && notBlank(accountNumber)) {
                Map<String, Object> bank = new LinkedHashMap<>();
                bank.put("bank_account_type", notBlank(po.bankAccountType)
                        ? po.bankAccountType : "BANK_ACCOUNT_TYPE_CORPORATE");
                if (notBlank(settle.bankName)) {
                    bank.put("account_bank", settle.bankName);
                }
                if (notBlank(po.bankAddressCode)) {
                    bank.put("bank_address_code", po.bankAddressCode);
                }
                if (notBlank(po.bankBranchId)) {
                    bank.put("bank_branch_id", po.bankBranchId);
                }
                fields.put("bank_account_info", bank);
                // 敏感字段走点路径，由适配器加密后并入嵌套组
                sensitive.put("bank_account_info.account_name", accountName);
                sensitive.put("bank_account_info.account_number", accountNumber);
            }
        } else if (notBlank(po.bankAddressCode) || notBlank(po.bankBranchId)) {
            // 无生效账户但银行组资料列已补录：只落结构，账户字段仍留空（不伪造账户）
            Map<String, Object> bank = new LinkedHashMap<>();
            if (notBlank(po.bankAddressCode)) {
                bank.put("bank_address_code", po.bankAddressCode);
            }
            if (notBlank(po.bankBranchId)) {
                bank.put("bank_branch_id", po.bankBranchId);
            }
            fields.put("bank_account_info", bank);
        }
        return new WxApplymentBiz(fields, sensitive);
    }

    private static String decryptQuietly(SecretCipher cipher, String tenantId, String cipherText) {
        if (cipherText == null || cipherText.isBlank()) {
            return null;
        }
        try {
            String plain = cipher.decrypt(tenantId, cipherText);
            return plain == null || plain.isBlank() ? null : plain;
        } catch (RuntimeException e) {
            // 解密失败（密钥不匹配/密文被篡改）不阻塞提交：结算账户组整体留空待补录
            return null;
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
