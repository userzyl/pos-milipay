const fs=require('fs');
const f='pay-web/apps/op/src/views/govern/MenusPanel.vue';
let t=fs.readFileSync(f,'utf8');
const css=`
.tree__toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-bottom: 8px;
}
.tree__search,
.tree__status {
  height: 32px;
  padding: 0 8px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}
.tree__search { flex: 1 1 150px; min-width: 120px; }
.tree__toggle {
  height: 32px;
  padding: 0 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.tree__row {
  display: flex;
  gap: 4px;
  align-items: center;
}
.tree__row .tree__item { flex: 1; min-width: 0; }
.tree__child-btn {
  flex: 0 0 auto;
  padding: 2px 6px;
  color: var(--accent);
  font-family: inherit;
  font-size: 11px;
  background: none;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}
`;
const i=t.lastIndexOf('</style>');
t=t.slice(0,i)+css+t.slice(i);
fs.writeFileSync(f,t);
console.log('css appended');
