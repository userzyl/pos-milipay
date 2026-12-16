import { SCENE_CODE } from './finance'
import type { Dict } from './types'

/**
 * 渠道官方支付场景 → 中台标准场景 映射。
 *
 * 为什么要这一层：中台支付场景是固定标准（`SCENE_CODE`：扫码主扫 / 公众号小程序 / APP / 付款码被扫 /
 * 小程序 / H5 / 刷脸 / 合单 / 分账），但各渠道官方文档里同一件事叫法完全不同 ——
 * 微信叫「JSAPI 支付 / Native 支付 / 付款码支付（MICROPAY）」，支付宝叫「当面付 / 手机网站支付」，
 * 银联叫「二维码主扫 / 被扫 / 网关支付」。页面选择渠道后，应展示该渠道**官方场景名**，
 * 并同时标注它对应到哪个**中台标准场景**；落库与接口传输统一用中台标准场景码。
 *
 * 映射原则：按业务语义对应，不按字面；渠道没有的场景不强行映射。
 */
export interface ChannelSceneEntry {
  /** 中台标准场景码（落库/接口值） */
  readonly sceneCode: string
  /** 渠道官方文档中的场景/产品名称（展示用） */
  readonly officialName: string
  /** 渠道官方技术标识（仅备注，不直接对外展示） */
  readonly officialCode?: string
}

/** 渠道编码 → 官方场景清单（顺序即页面展示顺序）。 */
export const CHANNEL_SCENE_MAP: Readonly<Record<string, readonly ChannelSceneEntry[]>> = {
  WXPAY: [
    { sceneCode: 'JSAPI', officialName: '公众号支付', officialCode: 'JSAPI' },
    { sceneCode: 'MINIPROGRAM', officialName: '小程序支付', officialCode: 'JSAPI（小程序）' },
    { sceneCode: 'NATIVE', officialName: 'Native 扫码支付', officialCode: 'NATIVE' },
    { sceneCode: 'BARCODE', officialName: '付款码支付', officialCode: 'MICROPAY' },
    { sceneCode: 'APP', officialName: 'App 支付', officialCode: 'APP' },
    { sceneCode: 'H5', officialName: 'H5 支付', officialCode: 'MWEB' },
    { sceneCode: 'FACE', officialName: '刷脸支付', officialCode: 'FACEPAY' },
    { sceneCode: 'COMBINE', officialName: '合单支付', officialCode: 'combine' },
    { sceneCode: 'SPLIT', officialName: '分账', officialCode: 'profitsharing' }
  ],
  ALIPAY: [
    { sceneCode: 'NATIVE', officialName: '当面付·扫码支付', officialCode: 'alipay.trade.precreate' },
    { sceneCode: 'BARCODE', officialName: '当面付·条码支付', officialCode: 'alipay.trade.pay' },
    { sceneCode: 'JSAPI', officialName: '生活号支付', officialCode: 'alipay.trade.create' },
    { sceneCode: 'MINIPROGRAM', officialName: '小程序支付', officialCode: 'alipay.trade.create' },
    { sceneCode: 'APP', officialName: 'App 支付', officialCode: 'alipay.trade.app.pay' },
    { sceneCode: 'H5', officialName: '手机网站支付', officialCode: 'alipay.trade.wap.pay' },
    { sceneCode: 'FACE', officialName: '刷脸支付' },
    { sceneCode: 'COMBINE', officialName: '合单支付' },
    { sceneCode: 'SPLIT', officialName: '分账', officialCode: 'alipay.trade.order.settle' }
  ],
  UNIONPAY: [
    { sceneCode: 'NATIVE', officialName: '二维码支付·主扫' },
    { sceneCode: 'BARCODE', officialName: '二维码支付·被扫' },
    { sceneCode: 'JSAPI', officialName: '公众号支付' },
    { sceneCode: 'H5', officialName: '手机网页支付（WAP）' },
    { sceneCode: 'APP', officialName: '手机控件支付（App 支付）' },
    { sceneCode: 'FACE', officialName: '刷脸支付' }
  ],
  DCEP: [
    { sceneCode: 'BARCODE', officialName: '被扫支付（付款码）' },
    { sceneCode: 'NATIVE', officialName: '主扫支付（扫码）' },
    { sceneCode: 'APP', officialName: 'App 拉起支付' },
    { sceneCode: 'H5', officialName: 'H5 拉起支付' },
    { sceneCode: 'JSAPI', officialName: '公众号/生活号拉起支付' },
    { sceneCode: 'MINIPROGRAM', officialName: '小程序拉起支付' }
  ]
}

/**
 * 取某渠道的官方场景清单；未登记的渠道（如 OTHER）回退为中台标准场景列表，
 * 官方名即中台名，保证界面不出现空下拉。
 */
export function channelScenes(channelCode: string | null | undefined): readonly ChannelSceneEntry[] {
  const key = (channelCode ?? '').trim().toUpperCase()
  const mapped = CHANNEL_SCENE_MAP[key]
  if (mapped && mapped.length > 0) return mapped
  return (SCENE_CODE as Dict).map((entry) => ({
    sceneCode: entry.code,
    officialName: entry.label
  }))
}

/** 查某渠道某中台标准场景对应的官方场景；未登记返回 undefined。 */
export function officialSceneOf(
  channelCode: string | null | undefined,
  sceneCode: string | null | undefined
): ChannelSceneEntry | undefined {
  const code = (sceneCode ?? '').trim().toUpperCase()
  return channelScenes(channelCode).find((item) => item.sceneCode === code)
}
