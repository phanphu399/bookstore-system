import { useState } from 'react'
import { Check, Copy, QrCode, ShieldCheck, HelpCircle, Sparkles } from 'lucide-react'
import { formatCurrency } from '@/lib/format.ts'
import { Button } from '@/features/shared/ui/Button.tsx'

interface SacombankPaymentCardProps {
  amount: number
  orderNumber?: string
  note?: string
  layout?: 'vertical' | 'horizontal' | 'auto'
  hideHeader?: boolean
  className?: string
}

/**
 * Thẻ thanh toán VietQR Sacombank:
 * - Chủ tài khoản: PHAN MY PHU — STK: 070136262120 (Sacombank STB)
 * - Sinh mã QR VietQR minh hoạ.
 * - Bản demo học thuật: chưa tích hợp gateway thật, đơn được xác nhận thủ công bởi nhân viên.
 */
export function SacombankPaymentCard({
  amount,
  orderNumber,
  note,
  layout = 'auto',
  hideHeader = false,
  className = '',
}: SacombankPaymentCardProps) {
  const [copiedField, setCopiedField] = useState<string | null>(null)

  const bankName = 'Sacombank (STB - 970403)'
  const accountNumber = '070136262120'
  const accountHolder = 'PHAN MY PHU'
  const transferContent = orderNumber?.trim() || (note?.trim() ?? '')

  // Sử dụng template qr_only để QR code vuông vức, sắc nét, không bị lồng card nhỏ bên trong ảnh
  const qrUrl = `https://img.vietqr.io/image/970403-${accountNumber}-qr_only.png?amount=${Math.round(
    amount,
  )}&addInfo=${encodeURIComponent(transferContent || 'THANH TOAN')}&accountName=${encodeURIComponent(accountHolder)}`

  const handleCopy = (text: string, field: string) => {
    navigator.clipboard.writeText(text).then(() => {
      setCopiedField(field)
      setTimeout(() => setCopiedField(null), 2000)
    })
  }

  const isVertical = layout === 'vertical'
  const isHorizontal = layout === 'horizontal'

  return (
    <div
      className={`rounded-2xl border border-blue-200/90 dark:border-blue-900/60 bg-gradient-to-br from-blue-50/60 via-background to-indigo-50/40 dark:from-blue-950/20 dark:via-card dark:to-indigo-950/20 p-4 sm:p-5 shadow-xs overflow-hidden ${className}`}
    >
      {/* Header (chỉ hiện khi không bị ẩn bởi Dialog/Modal) */}
      {!hideHeader && (
        <div className="flex items-center justify-between border-b border-border/60 pb-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-blue-600 text-white shadow-xs shrink-0">
              <QrCode className="h-4 w-4" />
            </div>
            <div>
              <h4 className="font-bold text-sm text-foreground flex items-center gap-1.5 flex-wrap">
                <span>VietQR Sacombank</span>
                <span className="inline-flex items-center rounded-full bg-amber-100 dark:bg-amber-950 text-amber-700 dark:text-amber-300 px-2 py-0.5 text-[10px] font-bold">
                  Xác nhận thủ công
                </span>
              </h4>
              <p className="text-[11px] text-muted-foreground">Mã QR minh hoạ — không yêu cầu chuyển tiền thật</p>
            </div>
          </div>
          <ShieldCheck className="h-5 w-5 text-blue-600 shrink-0 hidden sm:block" />
        </div>
      )}

      {/* Body: QR Image + Account Details */}
      <div
        className={`${!hideHeader ? 'mt-4' : 'mt-1'} ${
          isVertical
            ? 'flex flex-col gap-4'
            : isHorizontal
            ? 'grid gap-4 sm:grid-cols-[185px_1fr] items-center'
            : 'flex flex-col sm:flex-row gap-4 items-center'
        }`}
      >
        {/* QR Code Container (Không dùng aspect-square ở wrapper cha để không bị đè chữ 'Bản demo') */}
        <div className="flex flex-col items-center justify-center bg-white dark:bg-slate-900 p-3 rounded-2xl border border-border/80 shadow-xs shrink-0 w-44 sm:w-48 mx-auto">
          <div className="w-38 sm:w-42 aspect-square flex items-center justify-center overflow-hidden">
            <img
              src={qrUrl}
              alt="Mã QR Sacombank"
              referrerPolicy="no-referrer"
              className="w-full h-full object-contain rounded-lg block"
              loading="eager"
            />
          </div>
          <span className="mt-2 text-[10px] font-semibold text-amber-600 dark:text-amber-500 flex items-center gap-1">
            <Sparkles className="h-3 w-3 text-amber-500" /> Bản demo
          </span>
        </div>

        {/* Account Info Details */}
        <div className="flex-1 w-full space-y-2 text-xs min-w-0">
          {/* Ngân hàng */}
          <div className="flex items-center justify-between p-2 rounded-xl bg-background/80 border border-border/50">
            <span className="text-muted-foreground text-[11px]">Ngân hàng:</span>
            <span className="font-semibold text-foreground text-right truncate ml-2">{bankName}</span>
          </div>

          {/* Chủ tài khoản */}
          <div className="flex items-center justify-between p-2 rounded-xl bg-background/80 border border-border/50">
            <span className="text-muted-foreground text-[11px]">Chủ tài khoản:</span>
            <span className="font-bold text-foreground text-blue-600 dark:text-blue-400 uppercase text-right truncate ml-2">
              {accountHolder}
            </span>
          </div>

          {/* Số tài khoản */}
          <div className="flex items-center justify-between p-2 rounded-xl bg-background/80 border border-border/50 gap-2">
            <div className="min-w-0">
              <span className="text-muted-foreground block text-[10px]">Số tài khoản:</span>
              <span className="font-mono font-bold text-sm text-foreground">{accountNumber}</span>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => handleCopy(accountNumber, 'acc')}
              className="h-7 px-2 text-[11px] gap-1 rounded-lg shrink-0"
            >
              {copiedField === 'acc' ? <Check className="h-3 w-3 text-emerald-600" /> : <Copy className="h-3 w-3" />}
              <span>{copiedField === 'acc' ? 'Đã chép' : 'Chép'}</span>
            </Button>
          </div>

          {/* Số tiền */}
          <div className="flex items-center justify-between p-2 rounded-xl bg-background/80 border border-border/50 gap-2">
            <div className="min-w-0">
              <span className="text-muted-foreground block text-[10px]">Số tiền:</span>
              <span className="font-bold text-sm text-primary">{formatCurrency(amount)}</span>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => handleCopy(String(Math.round(amount)), 'amount')}
              className="h-7 px-2 text-[11px] gap-1 rounded-lg shrink-0"
            >
              {copiedField === 'amount' ? <Check className="h-3 w-3 text-emerald-600" /> : <Copy className="h-3 w-3" />}
              <span>{copiedField === 'amount' ? 'Đã chép' : 'Chép'}</span>
            </Button>
          </div>

          {/* Nội dung chuyển khoản */}
          <div className="flex items-center justify-between p-2 rounded-xl bg-background/80 border border-primary/20 bg-primary/5 gap-2">
            <div className="min-w-0">
              <span className="text-muted-foreground block text-[10px]">
                {orderNumber ? 'Nội dung CK (Mã đơn hàng):' : 'Nội dung CK:'}
              </span>
              <span className="font-mono font-bold text-xs text-primary truncate block">{transferContent}</span>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => handleCopy(transferContent, 'content')}
              className="h-7 px-2 text-[11px] gap-1 rounded-lg shrink-0"
            >
              {copiedField === 'content' ? <Check className="h-3 w-3 text-emerald-600" /> : <Copy className="h-3 w-3" />}
              <span>{copiedField === 'content' ? 'Đã chép' : 'Chép'}</span>
            </Button>
          </div>
        </div>
      </div>

      {/* Helper Footer */}
      <div className="mt-3 pt-2.5 border-t border-border/60 flex items-start gap-1.5 text-[11px] text-muted-foreground leading-relaxed">
        <HelpCircle className="h-3.5 w-3.5 shrink-0 text-blue-500 mt-0.5" />
        <span>
          {orderNumber ? (
            <>
              Vui lòng giữ nguyên nội dung chuyển khoản là mã đơn hàng{' '}
              <strong className="text-foreground font-mono">{orderNumber}</strong> để Admin dễ dàng tra cứu và cập nhật trạng thái đơn hàng.
            </>
          ) : (
            <>
              Bản demo học thuật: Mã đơn hàng chính thức sẽ được cấp ngay sau khi bạn bấm &ldquo;Đặt hàng&rdquo; để hoàn tất nội dung chuyển khoản.
            </>
          )}
        </span>
      </div>
    </div>
  )
}
