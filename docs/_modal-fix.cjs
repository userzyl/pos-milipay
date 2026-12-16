const fs=require('fs');
function rep(file,pairs){let t=fs.readFileSync(file,'utf8');for(const [a,b] of pairs){if(!t.includes(a)){console.log('MISS',file,a.slice(0,60));continue;}t=t.split(a).join(b);}fs.writeFileSync(file,t);}
// 1) PayDrawer: support v-model:open
rep('pay-web/packages/ui/src/components/PayDrawer.vue',[
  ["const emit = defineEmits<{ close: [] }>()","const emit = defineEmits<{ close: []; 'update:open': [open: boolean] }>()"],
  ["function close(): void {\n  emit('close')\n}","function close(): void {\n  emit('update:open', false)\n  emit('close')\n}"]
]);
// 2) ServiceProvidersView: explicit open + close
rep('pay-web/apps/op/src/views/merchant/ServiceProvidersView.vue',[
  ["    <PayDrawer\n      v-model:open=\"onboardOpen\"\n      title=\"新建服务商\"\n      subtitle=\"提交资质 → 审核主体 → 建号 → 分配渠道号源 → 签约与保证金 → 置启用\"\n      width=\"lg\"\n    >","    <PayDrawer\n      :open=\"onboardOpen\"\n      title=\"新建服务商\"\n      subtitle=\"提交资质 → 审核主体 → 建号 → 分配渠道号源 → 签约与保证金 → 置启用\"\n      width=\"lg\"\n      @close=\"onboardOpen = false\"\n    >"]
]);
// 3) RolesPanel: replace hand-rolled modal with PayDrawer
rep('pay-web/apps/op/src/views/govern/RolesPanel.vue',[
  ["    <Teleport to=\"body\">\n      <div v-if=\"showForm\" class=\"modal\" role=\"dialog\" aria-modal=\"true\">\n        <div class=\"modal__panel\">\n          <h3>{{ editing ? '编辑角色' : '新建角色' }}</h3>",
   "    <PayDrawer\n      :open=\"showForm\"\n      :title=\"editing ? '编辑角色' : '新建角色'\"\n      width=\"md\"\n      @close=\"showForm = false\"\n    >\n      <div class=\"modal__panel role-form\">\n          <h3>{{ editing ? '编辑角色' : '新建角色' }}</h3>"],
  ["          </div>\n        </div>\n      </div>\n    </Teleport>\n  </section>","          </div>\n      </div>\n    </PayDrawer>\n  </section>"]
]);
// 4) ActAsPanel: replace unstyled Teleport modal with PayDrawer
rep('pay-web/apps/op/src/views/govern/ActAsPanel.vue',[
  ["import { PayDataTable } from '@pos-web/ui'","import { PayDataTable, PayDrawer } from '@pos-web/ui'"],
  ["    <Teleport to=\"body\">\n      <div v-if=\"showApply\" class=\"modal\" role=\"dialog\" aria-modal=\"true\">\n        <div class=\"modal__panel\">\n          <h3>发起代操作</h3>",
   "    <PayDrawer\n      :open=\"showApply\"\n      title=\"发起代操作\"\n      subtitle=\"单次最长 24 小时；资金划付与调账不允许代操作\"\n      width=\"md\"\n      @close=\"showApply = false\"\n    >\n      <div class=\"modal__panel role-form\">"],
  ["          </div>\n        </div>\n      </div>\n    </Teleport>\n  </section>","          </div>\n      </div>\n    </PayDrawer>\n  </section>"]
]);
console.log('modal patches done');
