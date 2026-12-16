package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.domain.applyment.WxApplymentPayload;
import com.pay.milipay.merchant.repository.AgentRelationRepository;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.PromoterRelationRepository;
import com.pay.milipay.merchant.repository.PromoterRepository;
import com.pay.milipay.merchant.repository.SettlementAccountRepository;
import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.SpContractRepository;
import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import com.pay.milipay.merchant.repository.model.SpContractPO;
import com.pay.milipay.merchant.service.impl.MerchantAdminServiceImpl;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/** P1-9 / W18：进件提交携带完整 biz 结构（business_code + 主体/经营/结算账户组）。 */
class MerchantApplymentSubmitTest {

    private static final String TENANT = "t1";

    private MchProfileRepository mchMapper;
    private ApplymentRepository applymentMapper;
    private SettlementAccountRepository settlementAccountRepository;
    private MerchantApplymentService merchantApplymentService;
    private SecretCipher cipher;
    private MerchantAdminService service;

    @BeforeEach
    void setUp() {
        mchMapper = mock(MchProfileRepository.class);
        applymentMapper = mock(ApplymentRepository.class);
        settlementAccountRepository = mock(SettlementAccountRepository.class);
        merchantApplymentService = mock(MerchantApplymentService.class);
        cipher = mock(SecretCipher.class);
        SpContractRepository spContractMapper = mock(SpContractRepository.class);
        SpContractPO contract = new SpContractPO();
        contract.status = "EFFECTIVE";
        when(spContractMapper.selectOne(any())).thenReturn(contract);

        service = new MerchantAdminServiceImpl(mchMapper, mock(SpProfileRepository.class),
                mock(DirectProfileRepository.class), mock(MchAppRepository.class),
                mock(WebhookEndpointRepository.class), applymentMapper,
                mock(AgentRelationRepository.class), mock(PromoterRepository.class),
                mock(PromoterRelationRepository.class), mock(MchChangeRepository.class),
                mock(MerchantOutboxMessageRepository.class),
                channelQueryApi(), mock(org.springframework.beans.factory.ObjectProvider.class),
                spContractMapper, mock(SpDepositRepository.class));
        ReflectionTestUtils.setField(service, "merchantApplymentService",
                merchantApplymentService);
        ReflectionTestUtils.setField(service, "settlementAccountRepository",
                settlementAccountRepository);
        ReflectionTestUtils.setField(service, "settleCipherProvider", cipherProvider());
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<SecretCipher> cipherProvider() {
        org.springframework.beans.factory.ObjectProvider<SecretCipher> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(cipher);
        return provider;
    }

    private static ChannelQueryApi channelQueryApi() {
        ChannelQueryApi api = mock(ChannelQueryApi.class);
        when(api.directExclusive("WXPAY", "SRC1")).thenReturn(false);
        // S04：场景校验先按未过滤场景集取号源（null 变体）
        when(api.availableSources(eq(TENANT), eq("WXPAY"), eq(null))).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", TENANT, "EFFECTIVE",
                        0L, 0L, Set.of("S1"), Set.of(), 100)));
        when(api.availableSources(eq(TENANT), eq("WXPAY"), eq("S1"))).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", TENANT, "EFFECTIVE",
                        0L, 0L, Set.of("S1"), Set.of(), 100)));
        return api;
    }

    private MchProfilePO mch() {
        MchProfilePO po = new MchProfilePO();
        po.tenantId = TENANT;
        po.mchNo = "M1";
        po.mchName = "商户1";
        po.entryMode = "INDIRECT";
        return po;
    }

    private SettlementAccountPO effectiveSettle() {
        SettlementAccountPO po = new SettlementAccountPO();
        po.tenantId = TENANT;
        po.ownerNo = "M1";
        po.status = "EFFECTIVE";
        po.bankName = "工商银行";
        po.accountNameCipher = "enc(name)";
        po.accountNoCipher = "enc(no)";
        return po;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Map<String, Object> submitAndCaptureFields() {
        when(applymentMapper.insert(any(ApplymentPO.class))).thenReturn(1);
        when(merchantApplymentService.submit(any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.channel.ChannelApplymentApi
                        .ChannelApplymentView("BC1", "CH-AP-1", null,
                        null, "APPLYMENT_STATE_EDITTING", null, null, false));

        service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户1", "INDIRECT"));

        ArgumentCaptor<Map<String, Object>> fieldsCaptor =
                ArgumentCaptor.forClass((Class) Map.class);
        ArgumentCaptor<Map<String, String>> sensitiveCaptor =
                ArgumentCaptor.forClass((Class) Map.class);
        ArgumentCaptor<String> bizCodeCaptor = ArgumentCaptor.forClass(String.class);
        verify(merchantApplymentService).submit(eq(TENANT), eq("SRC1"), eq("WXPAY"),
                bizCodeCaptor.capture(), fieldsCaptor.capture(), sensitiveCaptor.capture());
        // business_code（W18 必填）= 平台进件单号 businessCode，进件结构必须同名携带
        assertThat(fieldsCaptor.getValue().get("business_code"))
                .isEqualTo(bizCodeCaptor.getValue());
        return Map.of("fields", fieldsCaptor.getValue(), "sensitive",
                sensitiveCaptor.getValue(), "bizCode", bizCodeCaptor.getValue());
    }

    @Test
    @SuppressWarnings("unchecked")
    void createApplymentSubmitsFullW18Structure() {
        when(mchMapper.selectOne(any())).thenReturn(null, mch());
        when(settlementAccountRepository.selectEffectiveForUpdate(TENANT, "MCH", "M1"))
                .thenReturn(effectiveSettle());
        when(cipher.decrypt(TENANT, "enc(name)")).thenReturn("商户1");
        when(cipher.decrypt(TENANT, "enc(no)")).thenReturn("6222021234567890");

        Map<String, Object> captured = submitAndCaptureFields();
        Map<String, Object> fields = (Map<String, Object>) captured.get("fields");
        Map<String, String> sensitive = (Map<String, String>) captured.get("sensitive");

        // business_code：W18 必填 = 平台进件单号（P-D3），形如 AP…
        assertThat((String) captured.get("bizCode")).startsWith("AP");
        // 主体资料组：merchant_name ← mch_profile.mch_name
        assertThat(fields.get("merchant_name")).isEqualTo("商户1");
        // 经营资料组：merchant_shortname 先取主体名称（品牌简称缺数据来源，待补录）
        assertThat(fields.get("merchant_shortname")).isEqualTo("商户1");
        // 结算账户组：来自 settlement_account EFFECTIVE（F09 验真结果）
        Map<String, Object> bank = (Map<String, Object>) fields.get("bank_account_info");
        assertThat(bank).isNotNull();
        assertThat(bank.get("bank_account_type")).isEqualTo("BANK_ACCOUNT_TYPE_CORPORATE");
        assertThat(bank.get("account_bank")).isEqualTo("工商银行");
        // 敏感字段走点路径，明文不进普通字段，由适配器按微信公钥加密后并入嵌套组
        assertThat(sensitive).containsEntry("bank_account_info.account_name", "商户1");
        assertThat(sensitive).containsEntry("bank_account_info.account_number",
                "6222021234567890");
        // W18 顶层不存在 mch_no（旧实现仅传 mch_no 已废止）
        assertThat(fields).doesNotContainKey("mch_no");
    }

    @Test
    @SuppressWarnings("unchecked")
    void createApplymentWithoutEffectiveSettleAccountLeavesBankGroupAbsent() {
        when(mchMapper.selectOne(any())).thenReturn(null, mch());
        when(settlementAccountRepository.selectEffectiveForUpdate(TENANT, "MCH", "M1"))
                .thenReturn(null);

        Map<String, Object> captured = submitAndCaptureFields();
        Map<String, Object> fields = (Map<String, Object>) captured.get("fields");

        assertThat((String) captured.get("bizCode")).startsWith("AP");
        assertThat(fields.get("merchant_name")).isEqualTo("商户1");
        assertThat(fields).doesNotContainKey("bank_account_info");
        assertThat((Map<String, String>) captured.get("sensitive")).isEmpty();
    }

    @Test
    void createApplymentWithoutExistingMerchantStillSubmitsBusinessCode() {
        // mch_no 未落档案的进件（纯新建主体）：主体组留空，business_code 必有
        when(mchMapper.selectOne(any())).thenReturn(null);
        when(settlementAccountRepository.selectEffectiveForUpdate(TENANT, "MCH", "M1"))
                .thenReturn(null);

        Map<String, Object> captured = submitAndCaptureFields();
        Map<String, Object> fields = (Map<String, Object>) captured.get("fields");

        assertThat((String) captured.get("bizCode")).startsWith("AP");
        assertThat(fields).doesNotContainKeys("merchant_name", "bank_account_info");
    }

    @Test
    @SuppressWarnings("unchecked")
    void payloadDecryptFailureKeepsBankGroupAbsent() {
        WxApplymentPayload.WxApplymentBiz biz = WxApplymentPayload.build(
                applyment("AP1"), mch(), effectiveSettle(), cipher);
        // 密文未配置解密桩 → 解密失败 → 结算账户组整体留空，不阻塞提交
        assertThat(biz.fields()).doesNotContainKey("bank_account_info");
        assertThat(biz.sensitiveFields()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void payloadMapsExistingTableFieldsIntoW18Groups() {
        ApplymentPO po = applyment("AP1");
        when(cipher.decrypt(TENANT, "enc(name)")).thenReturn("商户1");
        when(cipher.decrypt(TENANT, "enc(no)")).thenReturn("6222021234567890");

        WxApplymentPayload.WxApplymentBiz biz = WxApplymentPayload.build(
                po, mch(), effectiveSettle(), cipher);

        assertThat(biz.fields().get("business_code")).isEqualTo("AP1");
        assertThat(biz.fields().get("merchant_name")).isEqualTo("商户1");
        assertThat(biz.fields().get("merchant_shortname")).isEqualTo("商户1");
        Map<String, Object> bank =
                (Map<String, Object>) biz.fields().get("bank_account_info");
        assertThat(bank.get("bank_account_type")).isEqualTo("BANK_ACCOUNT_TYPE_CORPORATE");
        assertThat(bank.get("account_bank")).isEqualTo("工商银行");
        assertThat(biz.sensitiveFields())
                .containsEntry("bank_account_info.account_name", "商户1")
                .containsEntry("bank_account_info.account_number", "6222021234567890");
    }

    @Test
    void payloadSkipsBankGroupWhenAccountPendingNotEffective() {
        // 非 EFFECTIVE（如 PENDING 待复核）不算生效账户：组整体留空（F09 T+1 未生效）
        SettlementAccountPO pending = effectiveSettle();
        pending.status = "PENDING";
        WxApplymentPayload.WxApplymentBiz biz = WxApplymentPayload.build(
                applyment("AP1"), mch(), pending, cipher);

        assertThat(biz.fields()).doesNotContainKey("bank_account_info");
        assertThat(biz.sensitiveFields()).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void payloadMapsV18SubjectGroupsIntoW18Structure() {
        // S04 / v18：证件/联系人/门店/银行组补列 → W18 结构（敏感字段走点路径）
        ApplymentPO po = applyment("AP1");
        po.organizationType = "2401";
        po.idDocType = "IDENTIFICATION_TYPE_MAINLAND_IDCARD";
        po.idDocNumberCipher = "enc(name)";
        po.idDocValidFrom = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        po.idDocValidTo = java.time.LocalDateTime.of(2040, 1, 1, 0, 0);
        po.idDocMediaCipher = "enc(no)";
        po.contactName = "张三";
        po.contactPhoneCipher = "enc(name)";
        po.contactEmailCipher = "enc(no)";
        po.storeName = "门店1";
        po.storeAddress = "深圳市南山区";
        po.storeMediaCipher = "enc(name)";
        po.servicePhone = "400-000-0000";
        po.bankAddressCode = "440300";
        po.bankBranchId = "支行号";
        when(cipher.decrypt(TENANT, "enc(name)")).thenReturn("值A");
        when(cipher.decrypt(TENANT, "enc(no)")).thenReturn("值B");

        WxApplymentPayload.WxApplymentBiz biz = WxApplymentPayload.build(
                po, mch(), null, cipher);

        assertThat(biz.fields().get("organization_type")).isEqualTo("2401");
        Map<String, Object> idDoc = (Map<String, Object>) biz.fields().get("id_doc_info");
        assertThat(idDoc.get("id_doc_type")).isEqualTo("IDENTIFICATION_TYPE_MAINLAND_IDCARD");
        assertThat((Map<String, Object>) idDoc.get("id_doc_valid_time"))
                .containsEntry("from", "2020-01-01").containsEntry("to", "2040-01-01");
        assertThat(idDoc.get("id_doc_copy")).isEqualTo("值B");
        Map<String, Object> contact = (Map<String, Object>) biz.fields().get("contact_info");
        assertThat(contact.get("contact_name")).isEqualTo("张三");
        assertThat(contact.get("service_phone")).isEqualTo("400-000-0000");
        Map<String, Object> store = (Map<String, Object>) biz.fields().get("store_info");
        assertThat(store.get("store_name")).isEqualTo("门店1");
        assertThat(store.get("store_media_id")).isEqualTo("值A");
        // 敏感字段走点路径加密
        assertThat(biz.sensitiveFields())
                .containsEntry("id_doc_info.id_doc_number", "值A")
                .containsEntry("contact_info.mobile", "值A")
                .containsEntry("contact_info.email", "值B");
        // 无生效结算账户但银行组资料列已补录：只落结构，不伪造账户字段
        Map<String, Object> bank = (Map<String, Object>) biz.fields().get("bank_account_info");
        assertThat(bank.get("bank_address_code")).isEqualTo("440300");
        assertThat(bank.get("bank_branch_id")).isEqualTo("支行号");
        assertThat(biz.sensitiveFields()).doesNotContainKey("bank_account_info.account_name");
    }

    private static ApplymentPO applyment(String businessCode) {
        ApplymentPO po = new ApplymentPO();
        po.tenantId = TENANT;
        po.mchNo = "M1";
        po.applyNo = businessCode;
        po.businessCode = businessCode;
        po.channelCode = "WXPAY";
        po.sourceNo = "SRC1";
        return po;
    }

    // ---- S04：防重四要素（§6.5） ----

    @Test
    void createApplymentRejectsDuplicateCreditCodeAcrossMerchants() {
        // 同"统一社会信用代码"已被其他商户占用 → 拒绝，提示含 §6.5 四要素
        MchProfilePO dup = mch();
        dup.mchNo = "M0";
        dup.tenantId = "M0";
        dup.mchName = "存量商户";
        dup.spNo = "SP0";
        dup.creditCodeHash = com.pay.milipay.merchant.domain.policy.DedupFourElements
                .hash("91310000MA1FL5XXXX");
        when(mchMapper.selectOne(any())).thenReturn(null, dup);
        ApplymentPO latest = applyment("AP0");
        latest.mchNo = "M0";
        when(applymentMapper.selectOne(any())).thenReturn(latest);

        assertThatThrownBy(() -> service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户1", "INDIRECT",
                "91310000MA1FL5XXXX", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重复主体")
                .hasMessageContaining("商户名称=存量商户")   // ① 商户名称
                .hasMessageContaining("渠道=")               // ② 渠道
                .hasMessageContaining("原归属服务商=SP0")      // ③ 原归属服务商
                .hasMessageContaining("原号源=");             // ④ 原号源 + 子商户号
    }

    @Test
    void createApplymentRejectsDuplicateInFlightApplyment() {
        // 在途进件单占主体：未终结（非 REJECTED/CANCELED）即拒绝
        ApplymentPO inflight = applyment("AP9");
        inflight.mchNo = "M9";
        inflight.spNo = "SP9";
        inflight.creditCodeHash = com.pay.milipay.merchant.domain.policy.DedupFourElements
                .hash("91310000MA1FL5XXXX");
        when(mchMapper.selectOne(any())).thenReturn(null);
        when(applymentMapper.selectOne(any())).thenReturn(inflight);

        assertThatThrownBy(() -> service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户1", "INDIRECT",
                "91310000MA1FL5XXXX", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已有在途进件")
                .hasMessageContaining("AP9");
    }

    @Test
    void createApplymentPersistsHashesWithoutPlaintext() {
        when(mchMapper.selectOne(any())).thenReturn(null, mch());
        when(applymentMapper.selectOne(any())).thenReturn(null);
        when(applymentMapper.insert(any(ApplymentPO.class))).thenReturn(1);
        when(merchantApplymentService.submit(any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.channel.ChannelApplymentApi
                        .ChannelApplymentView("BC1", "CH-AP-1", null,
                        null, "APPLYMENT_STATE_EDITTING", null, null, false));

        service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户1", "INDIRECT",
                "91310000MA1FL5XXXX", "310110199001011234"));

        ArgumentCaptor<ApplymentPO> poCaptor = ArgumentCaptor.forClass(ApplymentPO.class);
        verify(applymentMapper).insert(poCaptor.capture());
        // 哈希落库，明文永不落库
        assertThat(poCaptor.getValue().creditCodeHash)
                .isEqualTo(com.pay.milipay.merchant.domain.policy.DedupFourElements
                        .hash("91310000MA1FL5XXXX"));
        assertThat(poCaptor.getValue().legalIdHash)
                .isEqualTo(com.pay.milipay.merchant.domain.policy.DedupFourElements
                        .hash("310110199001011234"));
    }

    @Test
    void createApplymentWithoutSubjectIdsSkipsDedup() {
        // 未采集防重要素（老调用方）：不做查重，保持既有行为
        when(mchMapper.selectOne(any())).thenReturn(null, mch());
        when(applymentMapper.selectOne(any())).thenReturn(null);
        when(applymentMapper.insert(any(ApplymentPO.class))).thenReturn(1);
        when(merchantApplymentService.submit(any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.channel.ChannelApplymentApi
                        .ChannelApplymentView("BC1", "CH-AP-1", null,
                        null, "APPLYMENT_STATE_EDITTING", null, null, false));

        service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S1", "SRC1", "C1", "商户1", "INDIRECT"));

        verify(applymentMapper).insert(any(ApplymentPO.class));
    }

    // ---- S04：号源场景 ⊇ 类目场景 ----

    @Test
    void createApplymentRejectsWhenSourceScenesMissRequestedScene() {
        // 所选号源未开通请求场景（回执集合缺 S2）→ 拒绝并指出缺失项
        ChannelQueryApi api = mock(ChannelQueryApi.class);
        when(api.directExclusive("WXPAY", "SRC1")).thenReturn(false);
        SpContractRepository spContractMapper = mock(SpContractRepository.class);
        SpContractPO contract = new SpContractPO();
        contract.status = "EFFECTIVE";
        when(spContractMapper.selectOne(any())).thenReturn(contract);
        when(api.availableSources(eq(TENANT), eq("WXPAY"), eq(null))).thenReturn(List.of(
                new ChannelQueryApi.SourceSnapshot("SRC1", "WXPAY", TENANT, "EFFECTIVE",
                        0L, 0L, Set.of("S1"), Set.of(), 100)));
        when(api.availableSources(eq(TENANT), eq("WXPAY"), eq("S2"))).thenReturn(List.of());
        service = new MerchantAdminServiceImpl(mchMapper, mock(SpProfileRepository.class),
                mock(DirectProfileRepository.class), mock(MchAppRepository.class),
                mock(WebhookEndpointRepository.class), applymentMapper,
                mock(AgentRelationRepository.class), mock(PromoterRepository.class),
                mock(PromoterRelationRepository.class), mock(MchChangeRepository.class),
                mock(MerchantOutboxMessageRepository.class), api,
                mock(org.springframework.beans.factory.ObjectProvider.class),
                spContractMapper, mock(SpDepositRepository.class));

        assertThatThrownBy(() -> service.createApplyment(TENANT, new MerchantAdminService.ApplyCommand(
                "M1", "SP1", "WXPAY", "S2", "SRC1", "C1", "商户1", "INDIRECT")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("号源场景不足")
                .hasMessageContaining("S2");
    }

    // ---- S04：驳回可重提（§6.3 驳回补件回环） ----

    @Test
    void advanceResubmitsRejectedApplymentToChannel() {
        // REJECTED 补件后 → SUBMITTED：重入渠道 ② 步，business_code 沿用同一编号
        ApplymentPO rejected = applyment("AP1");
        rejected.step = "REJECTED";
        rejected.status = "REJECTED";
        when(applymentMapper.selectOne(any())).thenReturn(rejected);
        when(applymentMapper.update(any(), any())).thenReturn(1);
        when(merchantApplymentService.submit(any(), any(), any(), any(), any(), any()))
                .thenReturn(new com.pay.milipay.contracts.channel.ChannelApplymentApi
                        .ChannelApplymentView("AP1", "CH-AP-1", null,
                        null, "APPLYMENT_STATE_AUDITING", null, null, false));
        when(mchMapper.selectOne(any())).thenReturn(mch());

        MerchantAdminService.ApplyView view = service.advance("AP1", "SUBMITTED");

        assertThat(view.step()).isEqualTo("SUBMITTED");
        assertThat(view.status()).isEqualTo("PENDING");
        assertThat(rejected.supplementCnt).isEqualTo(1);
        // 渠道重提：同一 business_code（P-D3 驳回重提沿用）
        verify(merchantApplymentService).submit(eq(TENANT), eq("SRC1"), eq("WXPAY"),
                eq("AP1"), any(), any());
    }

    @Test
    void advanceRejectsIllegalResubmissionFromActivated() {
        // ACTIVATED 为唯一终态：重提拒绝
        ApplymentPO activated = applyment("AP1");
        activated.step = "ACTIVATED";
        when(applymentMapper.selectOne(any())).thenReturn(activated);

        assertThatThrownBy(() -> service.advance("AP1", "SUBMITTED"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("非法");
    }

    // ---- S04 / W18：进件资料补录（v18 数据源列） ----

    @Test
    void fillApplymentProfileEncryptsSensitiveAndRejectsWhenUnfinished() {
        ApplymentPO po = applyment("AP1");
        po.step = "SUBMITTED";
        when(applymentMapper.selectOne(any())).thenReturn(po);
        when(applymentMapper.update(any(), any())).thenReturn(1);
        when(cipher.encrypt(TENANT, "310110199001011234")).thenReturn("enc(t1:310110199001011234)");
        when(cipher.encrypt(TENANT, "13800138000")).thenReturn("enc(t1:13800138000)");
        when(cipher.encrypt(TENANT, "ops@example.com")).thenReturn("enc(t1:ops@example.com)");
        when(cipher.encrypt(TENANT, "MEDIA_ID_1")).thenReturn("enc(t1:MEDIA_ID_1)");
        when(cipher.encrypt(TENANT, "MEDIA_ID_2")).thenReturn("enc(t1:MEDIA_ID_2)");

        service.fillApplymentProfile("AP1", new MerchantAdminService.ApplymentProfileInput(
                "2401", "IDENTIFICATION_TYPE_MAINLAND_IDCARD", "310110199001011234",
                null, null, "MEDIA_ID_1", "张三", "13800138000", "ops@example.com",
                "门店1", "地址1", "MEDIA_ID_2", "400-000-0000",
                "440300", "支行号", null), "op1");

        assertThat(po.idDocNumberCipher).isEqualTo("enc(t1:310110199001011234)");
        assertThat(po.contactPhoneCipher).isEqualTo("enc(t1:13800138000)");
        assertThat(po.contactEmailCipher).isEqualTo("enc(t1:ops@example.com)");
        assertThat(po.idDocMediaCipher).isEqualTo("enc(t1:MEDIA_ID_1)");
        assertThat(po.storeMediaCipher).isEqualTo("enc(t1:MEDIA_ID_2)");
        assertThat(po.organizationType).isEqualTo("2401");
        assertThat(po.bankAddressCode).isEqualTo("440300");
    }

    @Test
    void fillApplymentProfileRejectsOnReportingStep() {
        ApplymentPO po = applyment("AP1");
        po.step = "REPORTING";
        when(applymentMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.fillApplymentProfile("AP1",
                new MerchantAdminService.ApplymentProfileInput("2401", null, null,
                        null, null, null, null, null, null, null, null, null, null,
                        null, null, null), "op1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可补录");
    }
}
