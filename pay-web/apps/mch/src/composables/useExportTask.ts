import { useExportTask as createExportTask } from '@pos-web/access'
import { downloadExport, fetchExportTask, submitExport } from '@/api/export'
import { saveBlob } from '@/api/download'

/** 商户端导出任务：任务链 /v1/mch/export，轮询逻辑与平台端共用。 */
export function useExportTask() {
  return createExportTask({
    submit: submitExport,
    fetch: fetchExportTask,
    download: downloadExport,
    save: saveBlob
  })
}
