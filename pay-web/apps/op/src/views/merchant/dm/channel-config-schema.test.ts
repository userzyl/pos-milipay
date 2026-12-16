import { describe, expect, it } from 'vitest'
import {
  DM_CHANNEL_SPECS,
  channelSpecOf,
  defaultVersionOf,
  isSecretFieldKey,
  maskSecret,
  versionSpecOf
} from './channel-config-schema'

describe('直连渠道配置模板', () => {
  it('微信提供 V3 / V2 两套字段，且字段集合不同', () => {
    const wx = channelSpecOf('WXPAY')
    expect(wx?.versions.map((v) => v.value)).toEqual(['V3', 'V2'])
    const v3Keys = wx?.versions[0]?.fields.map((f) => f.key) ?? []
    const v2Keys = wx?.versions[1]?.fields.map((f) => f.key) ?? []
    expect(v3Keys).toContain('api_v3_key')
    expect(v3Keys).toContain('private_key')
    expect(v2Keys).toContain('api_key')
    expect(v2Keys).not.toContain('api_v3_key')
  })

  it('支付宝与微信字段不同，提供公钥/证书两套', () => {
    const ali = channelSpecOf('ALIPAY')
    expect(ali?.versions.map((v) => v.value)).toEqual(['RSA2', 'CERT'])
    const pubKeys = ali?.versions[0]?.fields.map((f) => f.key) ?? []
    const certKeys = ali?.versions[1]?.fields.map((f) => f.key) ?? []
    expect(pubKeys).toContain('alipay_public_key')
    expect(certKeys).toContain('app_cert')
    expect(pubKeys).not.toContain('api_v3_key')
  })

  it('未知渠道返回 undefined，版本不存在时回退首版本', () => {
    expect(channelSpecOf('NOPE')).toBeUndefined()
    expect(defaultVersionOf('WXPAY')).toBe('V3')
    expect(versionSpecOf('WXPAY', 'V9')?.value).toBe('V3')
  })

  it('密钥字段识别规则与后端一致', () => {
    expect(isSecretFieldKey('api_v3_key')).toBe(true)
    expect(isSecretFieldKey('private_key')).toBe(true)
    expect(isSecretFieldKey('sign_cert_pwd')).toBe(true)
    expect(isSecretFieldKey('mchid')).toBe(false)
    expect(isSecretFieldKey('alipay_public_key_next')).toBe(false)
    expect(maskSecret('sk_live_abcd1234')).toBe('sk_****1234')
    expect(maskSecret('')).toBe('')
  })

  it('每个渠道至少一个版本且每版本至少一个必填字段', () => {
    for (const spec of DM_CHANNEL_SPECS) {
      expect(spec.versions.length).toBeGreaterThan(0)
      for (const version of spec.versions) {
        expect(version.fields.some((f) => f.required)).toBe(true)
        expect(version.fields.every((f) => /^[a-z][a-z0-9_]*$/.test(f.key))).toBe(true)
      }
    }
  })
})
