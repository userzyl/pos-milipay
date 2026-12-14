import { describe, expect, it } from 'vitest'
import { h } from 'vue'
import { mount } from '@vue/test-utils'
import PayDataTable from './PayDataTable.vue'

const columns = [{ title: '支付单号', dataIndex: 'pay_no', key: 'pay_no' }]
const rows = [{ pay_no: 'PAY_20261206_001', amount: 100 }]

describe('PayDataTable', () => {
  it('有数据时渲染列表与总数', () => {
    const wrapper = mount(PayDataTable, {
      props: { columns, rows, rowKey: 'pay_no', total: 1 }
    })
    expect(wrapper.text()).toContain('PAY_20261206_001')
    expect(wrapper.text()).toContain('共 1 条')
  })

  it('加载、空、错、无权限态不渲染表格', () => {
    const loading = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', state: 'loading' }
    })
    expect(loading.text()).toContain('加载中')
    expect(loading.find('.ant-table').exists()).toBe(false)

    const empty = mount(PayDataTable, { props: { columns, rows: [], rowKey: 'pay_no' } })
    // 空态必须说明"为什么空"（需求 §18.2 第 5 条、基准 H3）：不得退化成"暂无数据"。
    // 列表默认场景是 filtered（筛选无结果），比 noData 更贴近列表页真实成因。
    expect(empty.text()).not.toContain('暂无数据')
    expect(empty.text()).toContain('没有符合筛选条件的记录')
    expect(empty.text()).toContain('筛选条件')

    const failed = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', state: 'error', errorText: '查询失败' }
    })
    expect(failed.text()).toContain('查询失败')

    const forbidden = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', state: 'forbidden' }
    })
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('emptyScene 可切换空态成因，且不因默认文案被遮住', () => {
    const notOpened = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', emptyScene: 'notOpened' }
    })
    expect(notOpened.text()).toContain('该项功能尚未开通')
    expect(notOpened.text()).toContain('不会回收')
    expect(notOpened.text()).not.toContain('没有符合筛选条件的记录')

    const firstUse = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', emptyScene: 'firstUse' }
    })
    expect(firstUse.text()).toContain('还没有产生任何数据')
  })

  it('emptyText 可逐字覆盖场景说明', () => {
    const wrapper = mount(PayDataTable, {
      props: { columns, rows: [], rowKey: 'pay_no', emptyText: '今日还没有交易记录' }
    })
    expect(wrapper.text()).toContain('今日还没有交易记录')
  })

  it('只读态渲染提示且保留数据', () => {
    const wrapper = mount(PayDataTable, {
      props: { columns, rows, rowKey: 'pay_no', state: 'readonly' }
    })
    expect(wrapper.text()).toContain('只读浏览')
    expect(wrapper.text()).toContain('PAY_20261206_001')
  })

  it('支持自定义单元格与操作列插槽', () => {
    const slotColumns = [
      { key: 'pay_no', title: '单号', dataIndex: 'pay_no' },
      { key: 'amount', title: '金额', dataIndex: 'amount' },
      { key: 'actions', title: '操作', dataIndex: 'actions' }
    ]
    const wrapper = mount(PayDataTable, {
      props: { columns: slotColumns, rows, rowKey: 'pay_no' },
      slots: {
        bodyCell: (slotProps: { column: { key?: string | number }; record: unknown }) => {
          const record = slotProps.record as Record<string, unknown>
          return h('span', slotProps.column.key === 'amount' ? `¥${record.amount}` : '单号')
        },
        actions: (slotProps: { record: unknown }) =>
          h('button', `查看${(slotProps.record as Record<string, unknown>).pay_no}`)
      }
    })
    expect(wrapper.text()).toContain('¥100')
    expect(wrapper.text()).toContain('查看PAY_20261206_001')
  })

  it('分页变化透传事件', async () => {
    const wrapper = mount(PayDataTable, {
      props: { columns, rows, rowKey: 'pay_no', total: 50, pageSize: 20 }
    })
    // 页脚已抽为 `PayTablePager`，类名随之改为 `footer__next`；行为不变。
    await wrapper.find('button.footer__next').trigger('click')
    expect(wrapper.emitted('page-change')?.[0]).toEqual([2, 20])
  })
})
