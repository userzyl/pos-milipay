import { describe, expect, it } from 'vitest'
import {
  PAY_EMPTY_DEFAULT_DESCRIPTION,
  PAY_PAGE_STATE_TEXT,
  emptyStateText,
  type EmptyScene
} from './state-text'

/**
 * 空态文案契约（需求 §18.2 第 5 条、基准 H3、docs/ux/五态与文案规范 §2）。
 *
 * 这组测试守的是"空态必须能解释原因"这条硬要求：
 * 只要有人把某个场景的说明改成"暂无数据"这类零信息文案，测试立刻红。
 */

const ALL_SCENES: readonly EmptyScene[] = [
  'noPermission',
  'noData',
  'filtered',
  'notOpened',
  'firstUse'
]

describe('emptyStateText', () => {
  it('五类场景各有标题与说明，且说明 ≥ 12 字', () => {
    for (const scene of ALL_SCENES) {
      const { title, description } = emptyStateText(scene)
      expect(title.length, `${scene} 标题不能为空`).toBeGreaterThan(0)
      expect(description.length, `${scene} 说明应 ≥ 12 字`).toBeGreaterThanOrEqual(12)
    }
  })

  it('任何场景都不得退化成"暂无数据"', () => {
    for (const scene of ALL_SCENES) {
      const { title, description } = emptyStateText(scene)
      expect(`${title}${description}`).not.toContain('暂无数据')
    }
  })

  it('五类场景标题互不相同，便于用户区分成因', () => {
    const titles = ALL_SCENES.map((scene) => emptyStateText(scene).title)
    expect(new Set(titles).size).toBe(ALL_SCENES.length)
  })

  it('filtered 场景会回显页面传入的筛选条件', () => {
    const hint = '时间 2026-12-01 至 2026-12-08、状态=成功'
    const { title, description } = emptyStateText('filtered', { filterHint: hint })
    expect(title).toBe('没有符合筛选条件的记录')
    expect(description).toContain(hint)
  })

  it('filtered 场景未传筛选条件时仍能说明原因', () => {
    const { description } = emptyStateText('filtered')
    expect(description).toContain('筛选条件')
    expect(description.length).toBeGreaterThanOrEqual(12)
  })

  it('filtered 场景忽略空白 hint，不产出空括号', () => {
    const { description } = emptyStateText('filtered', { filterHint: '   ' })
    expect(description).not.toContain('：。')
    expect(description).toContain('筛选条件')
  })

  it('noPermission 明确区分"没权限"与"没数据"', () => {
    const { description } = emptyStateText('noPermission')
    expect(description).toContain('权限')
    expect(description).toContain('不是数据为空')
  })

  it('notOpened 说明开通后存量数据不会被回收', () => {
    const { description } = emptyStateText('notOpened')
    expect(description).toContain('开通')
    expect(description).toContain('不会回收')
  })

  it('firstUse 说明数据由业务操作自动产生', () => {
    const { description } = emptyStateText('firstUse')
    expect(description).toContain('首次')
    expect(description).toContain('自动')
  })

  it('noData 说明查询已完成，避免用户以为请求失败', () => {
    const { description } = emptyStateText('noData')
    expect(description).toContain('查询已正常完成')
  })
})

describe('PAY_PAGE_STATE_TEXT', () => {
  it('五态文案齐备且不含"暂无数据"', () => {
    expect(Object.keys(PAY_PAGE_STATE_TEXT).sort()).toEqual([
      'empty',
      'error',
      'forbidden',
      'loading',
      'readonly'
    ])
    expect(PAY_PAGE_STATE_TEXT.empty).not.toBe('暂无数据')
  })

  it('空态默认说明与 noData 场景一致，两处不会漂移', () => {
    expect(PAY_EMPTY_DEFAULT_DESCRIPTION).toBe(emptyStateText('noData').description)
  })
})
