/**
 * 直连商户渠道配置模板（前端字段字典）。
 *
 * 为什么要有这份模板：微信 V3/V2、支付宝公钥/证书、银联、数币的凭据字段集合完全不同，
 * 用一套固定表单填所有渠道会逼着运营"把支付宝私钥填到微信框里"。
 * 这里按「渠道 → 版本 → 字段」三级描述，面板根据所选渠道/版本动态渲染字段。
 *
 * 约定：
 * - 字段 key 与后端 `config_json` 一一对应；后端只做通用校验与掩码，不认识具体渠道字段。
 * - `secret: true` 的字段读取只回掩码、留空表示不修改（规则与后端 `isSecretKey` 一致）。
 * - 所有展示文案必须是中文；渠道编码仅作为提交值。
 */

export interface ConfigFieldOption {
  readonly value: string
  readonly label: string
}

export interface ConfigFieldSpec {
  readonly key: string
  readonly label: string
  readonly kind?: 'text' | 'password' | 'textarea' | 'date'
  readonly required?: boolean
  readonly secret?: boolean
  readonly placeholder?: string
  readonly hint?: string
  readonly defaultValue?: string
  readonly options?: readonly ConfigFieldOption[]
  readonly minLength?: number
  readonly maxLength?: number
}

export interface ConfigVersionSpec {
  readonly value: string
  readonly label: string
  readonly fields: readonly ConfigFieldSpec[]
}

export interface ChannelConfigSpec {
  readonly code: string
  readonly label: string
  readonly description: string
  readonly versions: readonly ConfigVersionSpec[]
}

const NOTIFY_FIELD: ConfigFieldSpec = {
  key: 'notify_url',
  label: '支付结果回调地址',
  required: true,
  placeholder: 'https://your-domain/notify',
  hint: '必须是 https 地址；渠道不会向 http 地址回调。'
}

/** 渠道配置模板：顺序即下拉顺序（主流渠道在前）。 */
export const DM_CHANNEL_SPECS: readonly ChannelConfigSpec[] = [
  {
    code: 'WXPAY',
    label: '微信支付',
    description: '直连商户使用自己的微信支付商户号与 AppID 发起支付，按接入版本填写对应凭据。',
    versions: [
      {
        value: 'V3',
        label: 'APIv3（推荐）',
        fields: [
          {
            key: 'mchid',
            label: '微信支付商户号',
            required: true,
            placeholder: '如 1900000109',
            hint: '微信支付商户平台「商户号」，不是服务商商户号。'
          },
          {
            key: 'appid',
            label: '应用ID（AppID）',
            required: true,
            placeholder: '如 wx1234567890abcd',
            hint: '与商户号绑定的公众号 / 小程序 / 移动应用 AppID。'
          },
          {
            key: 'api_v3_key',
            label: 'APIv3 密钥',
            kind: 'password',
            required: true,
            secret: true,
            minLength: 32,
            hint: '商户平台设置的 32 位 APIv3 密钥；只显示末 4 位，留空表示不修改。'
          },
          {
            key: 'serial_no',
            label: '商户证书序列号',
            required: true,
            placeholder: '如 5F3A9C2E…',
            hint: '商户 API 证书的序列号，用于请求签名。'
          },
          {
            key: 'private_key',
            label: '商户 API 私钥',
            kind: 'textarea',
            required: true,
            secret: true,
            placeholder: '粘贴 apiclient_key.pem 的完整内容',
            hint: '只保存密文且只显示末 4 位；留空表示不修改。'
          },
          {
            key: 'platform_serial_no',
            label: '平台证书序列号（可选）',
            placeholder: '如 7132D72A…',
            hint: '启用平台证书验签时填写；使用微信支付公钥验签可留空。'
          },
          NOTIFY_FIELD
        ]
      },
      {
        value: 'V2',
        label: 'APIv2（旧版）',
        fields: [
          {
            key: 'mchid',
            label: '微信支付商户号',
            required: true,
            placeholder: '如 1900000109'
          },
          {
            key: 'appid',
            label: '应用ID（AppID）',
            required: true,
            placeholder: '如 wx1234567890abcd'
          },
          {
            key: 'api_key',
            label: 'APIv2 密钥',
            kind: 'password',
            required: true,
            secret: true,
            minLength: 32,
            hint: '商户平台「API 安全」里设置的 32 位密钥；留空表示不修改。'
          },
          {
            key: 'cert_path',
            label: '证书路径（可选）',
            placeholder: '如 /cert/apiclient_cert.p12',
            hint: '需要退款、分账等证书接口时填写；纯支付可不填。'
          },
          {
            key: 'cert_password',
            label: '证书密码（可选）',
            kind: 'password',
            secret: true,
            hint: 'p12 证书密码，默认与商户号相同；留空表示不修改。'
          },
          NOTIFY_FIELD
        ]
      }
    ]
  },
  {
    code: 'ALIPAY',
    label: '支付宝',
    description: '支付宝直连商户使用自己的应用私钥与支付宝公钥签名，支持公钥模式与公钥证书模式。',
    versions: [
      {
        value: 'RSA2',
        label: '公钥模式（RSA2）',
        fields: [
          {
            key: 'app_id',
            label: '应用ID（AppID）',
            required: true,
            placeholder: '如 2021000000000001',
            hint: '支付宝开放平台创建应用后分配的应用 ID。'
          },
          {
            key: 'private_key',
            label: '应用私钥',
            kind: 'textarea',
            required: true,
            secret: true,
            placeholder: '粘贴应用私钥（PKCS8 格式）',
            hint: '只显示末 4 位；留空表示不修改。'
          },
          {
            key: 'alipay_public_key',
            label: '支付宝公钥',
            kind: 'textarea',
            required: true,
            placeholder: '粘贴支付宝公钥',
            hint: '开放平台「接口加签方式」里查看的支付宝公钥（非应用公钥）。'
          },
          {
            key: 'gateway_url',
            label: '网关地址',
            defaultValue: 'https://openapi.alipay.com/gateway.do',
            hint: '一般保持默认；沙箱环境填写沙箱网关。'
          },
          NOTIFY_FIELD
        ]
      },
      {
        value: 'CERT',
        label: '公钥证书模式',
        fields: [
          {
            key: 'app_id',
            label: '应用ID（AppID）',
            required: true,
            placeholder: '如 2021000000000001'
          },
          {
            key: 'private_key',
            label: '应用私钥',
            kind: 'textarea',
            required: true,
            secret: true,
            hint: '只显示末 4 位；留空表示不修改。'
          },
          {
            key: 'app_cert',
            label: '应用公钥证书',
            kind: 'textarea',
            required: true,
            placeholder: '粘贴 appCertPublicKey 证书内容'
          },
          {
            key: 'alipay_public_cert',
            label: '支付宝公钥证书',
            kind: 'textarea',
            required: true,
            placeholder: '粘贴 alipayCertPublicKey_RSA2 证书内容'
          },
          {
            key: 'alipay_root_cert',
            label: '支付宝根证书',
            kind: 'textarea',
            required: true,
            placeholder: '粘贴 alipayRootCert 证书内容'
          },
          {
            key: 'gateway_url',
            label: '网关地址',
            defaultValue: 'https://openapi.alipay.com/gateway.do'
          },
          NOTIFY_FIELD
        ]
      }
    ]
  },
  {
    code: 'UNIONPAY',
    label: '银联·银行',
    description: '银联全渠道直连商户，需要签名证书与加密证书两套凭据。',
    versions: [
      {
        value: '5.1.0',
        label: '全渠道 5.1.0',
        fields: [
          {
            key: 'mer_id',
            label: '银联商户号',
            required: true,
            placeholder: '如 898110000000001',
            hint: '银联入网后分配的 15 位商户号。'
          },
          {
            key: 'sign_cert',
            label: '签名证书',
            kind: 'textarea',
            required: true,
            placeholder: '粘贴签名证书内容或证书路径',
            hint: '用于请求签名（.pfx / .cer 内容）。'
          },
          {
            key: 'sign_cert_pwd',
            label: '签名证书密码',
            kind: 'password',
            required: true,
            secret: true,
            hint: '只显示末 4 位；留空表示不修改。'
          },
          {
            key: 'enc_cert',
            label: '加密证书（可选）',
            kind: 'textarea',
            placeholder: '粘贴加密证书内容或证书路径',
            hint: '敏感信息加密时使用；不启用可留空。'
          },
          {
            key: 'enc_cert_pwd',
            label: '加密证书密码（可选）',
            kind: 'password',
            secret: true
          },
          NOTIFY_FIELD
        ]
      }
    ]
  },
  {
    code: 'DCEP',
    label: '数字人民币',
    description: '数字人民币直连商户，使用运营机构分配的商户号与接口密钥。',
    versions: [
      {
        value: 'V1',
        label: '标准版',
        fields: [
          {
            key: 'mer_id',
            label: '数币商户号',
            required: true,
            placeholder: '如 1000012345678901'
          },
          {
            key: 'operator',
            label: '运营机构',
            required: true,
            placeholder: '如 工商银行 / 网商银行',
            hint: '受理钱包对应的数字人民币运营机构。'
          },
          {
            key: 'api_key',
            label: '接口密钥',
            kind: 'password',
            required: true,
            secret: true,
            hint: '只显示末 4 位；留空表示不修改。'
          },
          NOTIFY_FIELD
        ]
      }
    ]
  },
  {
    code: 'OTHER',
    label: '其他渠道',
    description: '未归入以上四类的渠道，按通用字段维护，需由技术确认适配器。',
    versions: [
      {
        value: 'V1',
        label: '通用版',
        fields: [
          {
            key: 'merchant_no',
            label: '商户号',
            required: true,
            placeholder: '渠道侧分配的商户编号'
          },
          {
            key: 'app_id',
            label: '应用ID（可选）',
            placeholder: '如渠道要求应用标识则填写'
          },
          {
            key: 'api_key',
            label: '接口密钥',
            kind: 'password',
            required: true,
            secret: true,
            hint: '只显示末 4 位；留空表示不修改。'
          },
          NOTIFY_FIELD
        ]
      }
    ]
  }
] as const

/** 按渠道编码取模板；未知编码返回 `undefined`，由调用方决定是否回退到「其他渠道」。 */
export function channelSpecOf(code: string): ChannelConfigSpec | undefined {
  return DM_CHANNEL_SPECS.find((item) => item.code === code)
}

/** 按渠道 + 版本取字段模板；版本不存在时回退该渠道第一个版本。 */
export function versionSpecOf(code: string, version: string): ConfigVersionSpec | undefined {
  const channel = channelSpecOf(code)
  if (!channel) return undefined
  return channel.versions.find((item) => item.value === version) ?? channel.versions[0]
}

/** 渠道的默认版本（第一个版本）。 */
export function defaultVersionOf(code: string): string {
  return channelSpecOf(code)?.versions[0]?.value ?? ''
}

/**
 * 是否密钥字段（与后端 `DmChannelConfigServiceImpl.isSecretKey` 保持同一条规则）。
 * 用于判断"输入框留空时显示当前掩码"以及表单必填豁免。
 */
export function isSecretFieldKey(key: string): boolean {
  const lower = key.toLowerCase()
  return (
    lower.includes('secret') ||
    lower.includes('private_key') ||
    lower.includes('password') ||
    lower.includes('pwd') ||
    lower.endsWith('_key')
  )
}

/** 掩码（前端仅用于校验展示一致性，正式掩码由后端返回）。 */
export function maskSecret(value: string): string {
  const trimmed = value.trim()
  if (!trimmed) return ''
  if (trimmed.length <= 4) return 'sk_****'
  return `sk_****${trimmed.slice(-4)}`
}
