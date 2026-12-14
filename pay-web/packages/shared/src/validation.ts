/**
 * 通用参数收敛（F10 §6、12 §8）。
 *
 * 分页默认 20、上限 100；前端不得传更大值，深分页走服务端游标。
 */

export const PAGE_SIZE_DEFAULT = 20
export const PAGE_SIZE_MAX = 100

export function clampPageSize(value: number | null | undefined): number {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return PAGE_SIZE_DEFAULT
  }
  const integer = Math.trunc(value)
  if (integer < 1) return 1
  if (integer > PAGE_SIZE_MAX) return PAGE_SIZE_MAX
  return integer
}

export function clampPage(value: number | null | undefined): number {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return 1
  }
  return Math.max(1, Math.trunc(value))
}

/** 权限码格式：<域>.<对象>.<动作>[.<限定>]（02/06 §4.1）。 */
const PERMISSION_PATTERN = /^[a-z][a-z0-9_]*(?:\.[a-z][a-z0-9_]*){2,3}$/

export function isPermissionCode(value: string): boolean {
  return PERMISSION_PATTERN.test(value)
}
