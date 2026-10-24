import { Download } from 'lucide-react'
import { Button } from '@/features/shared/ui/Button.tsx'
import { downloadCsv } from '@/lib/csv.ts'

export interface CsvExportSpec {
  filename: string
  headers: string[]
  rows: unknown[][]
}

interface ExportCsvButtonProps extends CsvExportSpec {
  className?: string
}

/**
 * Nút "Xuất CSV" cho bảng quản trị (docs UC #16).
 * Nhận sẵn headers + rows (không query thêm) để export dữ liệu đang xem.
 */
export function ExportCsvButton({ filename, headers, rows, className }: ExportCsvButtonProps) {
  return (
    <Button
      type="button"
      variant="outline"
      size="sm"
      className={className}
      disabled={rows.length === 0}
      onClick={() => downloadCsv(filename, headers, rows)}
      title="Xuất dữ liệu đang hiển thị ra file CSV"
    >
      <Download className="mr-1.5 h-3.5 w-3.5" /> Xuất CSV
    </Button>
  )
}