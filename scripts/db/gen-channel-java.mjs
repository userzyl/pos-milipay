#!/usr/bin/env node
/**
 * Generate MyBatis-Plus PO/Mapper for the 12 channel-domain tables from the
 * reviewed DDL. Generated files are plain data holders with public fields to
 * avoid Lombok/setter boilerplate; mapper behavior is unchanged.
 */
import fs from 'node:fs';

const TABLES = [
  'channel', 'channel_capability', 'channel_status_map', 'category', 'source',
  'source_capacity', 'source_scene', 'source_appid', 'source_param',
  'source_health', 'cost_version', 'channel_maintain_window'
];
const ddl = fs.readFileSync('db/ddl/platform.sql', 'utf8');
const root = 'pay-modules/pay-channel/src/main/java/com/pay/milipay/channel';

function pascal(name) {
  return name.split('_').map((s) => s.charAt(0).toUpperCase() + s.slice(1)).join('');
}
function camel(name) {
  const p = pascal(name);
  return p.charAt(0).toLowerCase() + p.slice(1);
}
function javaType(sqlType) {
  const t = sqlType.toUpperCase();
  if (t.startsWith('BIGINT')) return 'Long';
  if (t.startsWith('INT') || t.startsWith('SMALLINT') || t.startsWith('TINYINT')) return 'Integer';
  if (t.startsWith('DECIMAL')) return 'java.math.BigDecimal';
  if (t.startsWith('DATETIME')) return 'java.time.LocalDateTime';
  if (t.startsWith('DATE')) return 'java.time.LocalDate';
  return 'String';
}

for (const table of TABLES) {
  const start = ddl.indexOf(`CREATE TABLE \`${table}\``);
  if (start < 0) throw new Error(`missing table ${table}`);
  const end = ddl.indexOf('\n) ENGINE', start);
  if (end < 0) throw new Error(`unterminated table ${table}`);
  const body = ddl.slice(start, end);
  const fields = [];
  for (const line of body.split('\n')) {
    const m = /^  `([a-z0-9_]+)` ([A-Za-z0-9_]+(?:\([^)]*\))?(?:\s+UNSIGNED)?)/i.exec(line);
    if (!m) continue;
    if (m[1] === 'id') continue;
    fields.push({ column: m[1], field: camel(m[1]), type: javaType(m[2]) });
  }
  const cls = pascal(table) + 'PO';
  const imports = new Set();
  if (fields.some((f) => f.type === 'Long')) imports.add('java.lang.Long');
  if (fields.some((f) => f.type === 'Integer')) imports.add('java.lang.Integer');
  if (fields.some((f) => f.type.startsWith('java.time'))) imports.add(fields.find((f) => f.type.startsWith('java.time')).type);
  if (fields.some((f) => f.type === 'java.math.BigDecimal')) imports.add('java.math.BigDecimal');
  imports.add('com.baomidou.mybatisplus.annotation.IdType');
  imports.add('com.baomidou.mybatisplus.annotation.TableId');
  imports.add('com.baomidou.mybatisplus.annotation.TableName');

  const entity = `package com.pay.milipay.channel.entity;

${[...imports].map((i) => `import ${i};`).join('\n')}

/**
 * ${table} 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("${table}")
public class ${cls} {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

${fields.map((f) => `    /** ${f.column} */\n    public ${f.type} ${f.field};`).join('\n\n')}
}
`;
  fs.mkdirSync(`${root}/entity`, { recursive: true });
  fs.writeFileSync(`${root}/entity/${cls}.java`, entity);

  const mapper = `package com.pay.milipay.channel.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pay.milipay.channel.entity.${cls};
import org.apache.ibatis.annotations.Mapper;

/** ${table} 基础 CRUD；复杂查询必须显式带 tenant/owner 谓词。 */
@Mapper
public interface ${cls.replace('PO', '')}Mapper extends BaseMapper<${cls}> {
}
`;
  fs.mkdirSync(`${root}/mapper`, { recursive: true });
  fs.writeFileSync(`${root}/mapper/${cls.replace('PO', '')}Mapper.java`, mapper);
}
console.log(`generated ${TABLES.length} PO/Mapper pairs`);
