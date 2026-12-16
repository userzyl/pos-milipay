import { afterEach, describe, expect, it } from 'vitest'
import { h, nextTick } from 'vue'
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
      props: { columns, rows, rowKey: 'pay_no', total: 50, pageSize: 10 }
    })
    // 页脚已抽为 `PayTablePager`，类名随之改为 `footer__next`；每页条数上限 10。
    await wrapper.find('button.footer__next').trigger('click')
    expect(wrapper.emitted('page-change')?.[0]).toEqual([2, 10])
  })

  /*
   * 响应式表格（按 priority 裁列 + <768 卡片化）。
   *
   * 这些断言守的是"窄屏不能把关键列切掉"这条业务要求：
   * 表可以少列，但单号/状态/操作必须始终可见 —— 否则用户在手机上
   * 看到一行数据却不知道它是什么、也没法操作。
   */
  describe('响应式裁列', () => {
    const responsiveColumns = [
      { key: 'pay_no', title: '支付单号', dataIndex: 'pay_no', priority: 1 as const },
      { key: 'amount', title: '金额', dataIndex: 'amount', priority: 1 as const },
      { key: 'channel', title: '渠道', dataIndex: 'channel', priority: 2 as const },
      { key: 'adapter', title: '适配器', dataIndex: 'adapter', priority: 3 as const },
      { key: 'actions', title: '操作', dataIndex: 'actions', priority: 1 as const }
    ]

    const setWidth = (width: number): void => {
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: width })
      window.dispatchEvent(new Event('resize'))
    }

    afterEach(() => {
      setWidth(1440)
    })

    it('宽屏（≥1200）显示全部列', async () => {
      setWidth(1440)
      const wrapper = mount(PayDataTable, {
        props: { columns: responsiveColumns, rows, rowKey: 'pay_no' }
      })
      await nextTick()
      const headers = wrapper.findAll('table thead th').map((th) => th.text())
      expect(headers).toEqual(['序号', '支付单号', '金额', '渠道', '适配器', '操作'])
    })

    it('平板（1024–1199）隐掉 priority 3，保留关键列', async () => {
      setWidth(1100)
      const wrapper = mount(PayDataTable, {
        props: { columns: responsiveColumns, rows, rowKey: 'pay_no' }
      })
      await nextTick()
      const headers = wrapper.findAll('table thead th').map((th) => th.text())
      expect(headers).toEqual(['序号', '支付单号', '金额', '渠道', '操作'])
      expect(headers).not.toContain('适配器')
    })

    it('窄平板（768–1023）只保留 priority 1，且操作列始终在', async () => {
      setWidth(900)
      const wrapper = mount(PayDataTable, {
        props: { columns: responsiveColumns, rows, rowKey: 'pay_no' }
      })
      await nextTick()
      const headers = wrapper.findAll('table thead th').map((th) => th.text())
      expect(headers).toEqual(['序号', '支付单号', '金额', '操作'])
    })

    it('手机（<768）改为卡片，不渲染表格', async () => {
      setWidth(480)
      const wrapper = mount(PayDataTable, {
        props: { columns: responsiveColumns, rows, rowKey: 'pay_no' }
      })
      await nextTick()
      expect(wrapper.find('table').exists()).toBe(false)
      expect(wrapper.findAll('.pay-data-table__card')).toHaveLength(rows.length)
      // 卡片里必须有主值，否则一条记录认不出来
      expect(wrapper.text()).toContain('PAY_20261206_001')
    })
  })
})

describe('PayDataTable 内置搜索与分页', () => {
  it('未传 total 时按 pageSize 内置分页，不一次性渲染全部行', () => {
    const many = Array.from({ length: 25 }, (_, i) => ({
      pay_no: `PAY_${String(i + 1).padStart(3, '0')}`
    }))
    const wrapper = mount(PayDataTable, {
      props: { columns, rows: many, rowKey: 'pay_no', pageSize: 10 }
    })
    expect(wrapper.findAll('tbody tr')).toHaveLength(10)
    expect(wrapper.text()).toContain('共 25 条')
    expect(wrapper.text()).toContain('10 条/页')
    expect(wrapper.text()).toContain('1 / 3')
  })

  it('内置关键字搜索按当前列过滤，并给出匹配统计', async () => {
    const many = [
      { pay_no: 'PAY_001', name: '张三火锅店' },
      { pay_no: 'PAY_002', name: '王五便利店' }
    ]
    const cols = [
      { title: '单号', dataIndex: 'pay_no', key: 'pay_no' },
      { title: '商户', dataIndex: 'name', key: 'name' }
    ]
    const wrapper = mount(PayDataTable, {
      props: { columns: cols, rows: many, rowKey: 'pay_no' }
    })
    const input = wrapper.find('.pay-data-table__search-input')
    expect(input.exists()).toBe(true)
    await input.setValue('火锅')
    expect(wrapper.text()).toContain('PAY_001')
    expect(wrapper.text()).not.toContain('PAY_002')
    expect(wrapper.text()).toContain('匹配 1 条 / 全部 2 条')
  })

  it('searchable=false 时不渲染内置搜索框', () => {
    const wrapper = mount(PayDataTable, {
      props: { columns, rows, rowKey: 'pay_no', searchable: false }
    })
    expect(wrapper.find('.pay-data-table__search-input').exists()).toBe(false)
  })
})
