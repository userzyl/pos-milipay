package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * source_credential（V51 / §4.12.2）：号源级渠道凭证。
 *
 * <p>密文列只写不读：任何对外的查询都必须经 Service 裁剪成"末 4 位 + 到期日 + 状态"，
 * 不得把本 PO 直接返回前端或写日志。</p>
 */
@TableName("source_credential")
public class SourceCredentialPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String sourceNo;
    public String channelCode;
    public String credentialVersion;
    public String status;
    public String spMchIdCipher;
    public String subMchIdCipher;
    public String spAppIdCipher;
    public String subAppIdCipher;
    public String appIdCipher;
    public String appAuthTokenCipher;
    public String apiV3KeyCipher;
    public String privateKeyCipher;
    public String serialNoTail;
    public String publicKeyCipher;
    public String appCertSnCipher;
    public String rootCertSnCipher;
    public Integer partnerMode;
    public LocalDateTime expireAt;
    public LocalDateTime effectiveFrom;
    public LocalDateTime retiredAt;
    public String approvedBy;
    public String opNo;
    public String remark;
    /** 凭证环境：PROD / SANDBOX（M06）。 */
    public String env;

    /** M03：完整商户 API 证书序列号（密文）；serial_no_tail 仅展示用。 */
    public String serialNoCipher;
    /** M03：微信支付公钥 ID（PUB_KEY_ID_...）。 */
    public String wxPublicKeyId;
    /** M03：签名模式（微信 PUB_KEY / CERT；支付宝 PUBLIC_KEY / PUBLIC_CERT）。 */
    public String signMode;

    /** F16：应用公钥证书（PEM 密文）。 */
    public String appPublicCertCipher;
    /** F16：支付宝公钥证书（PEM 密文），证书模式验签用。 */
    public String alipayPublicCertCipher;
    /** F16：支付宝根证书链（PEM 密文），计算 alipay_root_cert_sn 用。 */
    public String alipayRootCertCipher;

    /** S13：微信 APIv2 密钥（32 字节，密文，只写不读）。 */
    public String v2ApiKeyCipher;
    /** S13：微信商户 API 证书 PEM（密文）；V2 撤销双向 TLS 用，与 APIv3 同一套证书。 */
    public String clientCertPemCipher;

    public SourceCredentialPO() {
    }
}
