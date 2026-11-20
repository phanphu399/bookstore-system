import { formatCurrency, formatDateTime } from '@/lib/format.ts'
import type { OrderResponse } from '@/types/commerce.ts'

/**
 * Chế độ in từ chi tiết đơn hàng.
 *
 * - `packing-slip`: phiếu đóng gói & giao hàng — dán lên kiện, không có giá trị kế toán.
 * - `invoice`: hoá đơn bán hàng — dùng để đối soát, có số hoá đơn và chữ ký bên bán.
 */
export type PrintDocumentMode = 'packing-slip' | 'invoice'

const STORE = {
  name: 'Novera STORE',
  tagline: 'Hệ thống NOVERA - Tri thức & Công nghệ Trực tuyến',
  hotline: '1900 8888',
  website: 'Novera.vn',
} as const

function paymentLabel(method: OrderResponse['paymentMethod']): string {
  return method === 'BANK_TRANSFER' ? 'Chuyển khoản VietQR Sacombank' : 'Thu tiền khi nhận hàng (COD)'
}

/**
 * Hai mẫu in chỉ hiện khi in (không chiếm không gian trên màn hình).
 *
 * <p>Tách riêng khỏi trang chi tiết để mỗi mẫu là một tài liệu độc lập: trước đây
 * phiếu giao hàng và (chưa có) hoá đơn dính chung một khối, in ra là một trang
 * lẫn lộn hai loại giấy tờ với hai mục đích khác nhau.
 */
export function OrderPrintDocuments({
  order,
  mode,
}: {
  order: OrderResponse
  mode: PrintDocumentMode
}) {
  const shippingFee = order.shippingFee ?? 0
  const shippingDiscount = order.shippingDiscount ?? 0
  // discountAmount đã gồm cả phần trừ phí ship — tách ra để không tính trùng.
  const discount = Math.max((order.discountAmount ?? 0) - shippingDiscount, 0)
  const totalQuantity = order.items.reduce((sum, item) => sum + item.quantity, 0)
  const printedAt = formatDateTime(new Date().toISOString())

  return (
    <div className="hidden print:block font-sans text-black bg-white dark:bg-slate-900">
      {mode === 'packing-slip' && (
        <section className="p-8">
          <header className="border-b-2 border-black pb-4 mb-6">
            <div className="flex justify-between items-start">
              <div>
                <h1 className="text-2xl font-black uppercase tracking-wider">{STORE.name}</h1>
                <p className="text-xs text-gray-600 dark:text-slate-400 mt-1">{STORE.tagline}</p>
                <p className="text-xs text-gray-600 dark:text-slate-400">
                  Hotline: {STORE.hotline} · Website: {STORE.website}
                </p>
              </div>
              <div className="text-right">
                <h2 className="text-lg font-bold">PHIẾU ĐÓNG GÓI & GIAO HÀNG</h2>
                <p className="font-mono text-sm font-bold mt-1">Mã đơn: #{order.orderNumber}</p>
                <p className="text-xs text-gray-500 dark:text-slate-400">Ngày in: {printedAt}</p>
              </div>
            </div>
          </header>

          <div className="grid grid-cols-2 gap-6 p-4 rounded border border-gray-300 dark:border-slate-700 mb-6 text-xs">
            <div>
              <span className="font-bold text-gray-600 dark:text-slate-400 block uppercase">Người nhận hàng:</span>
              <p className="font-bold text-sm mt-1">{order.shippingName}</p>
              <p className="mt-0.5">
                Số điện thoại: <strong>{order.shippingPhone}</strong>
              </p>
              <p className="mt-0.5 leading-relaxed">Địa chỉ: {order.shippingAddress}</p>
            </div>
            <div>
              <span className="font-bold text-gray-600 dark:text-slate-400 block uppercase">Thông tin thanh toán:</span>
              <p className="mt-1">
                Hình thức: <strong>{paymentLabel(order.paymentMethod)}</strong>
              </p>
              <p className="mt-0.5">Thời gian đặt: {formatDateTime(order.createdAt)}</p>
              {order.note && <p className="mt-1 italic text-gray-700 dark:text-slate-300">Ghi chú: {order.note}</p>}
            </div>
          </div>

          <table className="w-full text-xs border border-collapse border-gray-300 dark:border-slate-700 mb-6">
            <thead>
              <tr className="bg-gray-100 dark:bg-slate-900 text-left">
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-10 text-center">STT</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2">Tên sách</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-20 text-center">Số lượng</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-28 text-right">Đơn giá</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-28 text-right">Thành tiền</th>
              </tr>
            </thead>
            <tbody>
              {order.items.map((item, idx) => (
                <tr key={`${item.bookId ?? item.bookTitle}-${idx}`}>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-center">{idx + 1}</td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 font-medium">{item.bookTitle}</td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-center font-bold">
                    {item.quantity}
                  </td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-right">
                    {formatCurrency(item.unitPrice)}
                  </td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-right font-bold">
                    {formatCurrency(item.subtotal)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          <div className="flex justify-end mb-8 text-xs">
            <div className="w-64 space-y-1.5">
              <div className="flex justify-between">
                <span>Tổng tiền hàng:</span>
                <span className="font-medium">{formatCurrency(order.subtotal)}</span>
              </div>
              <div className="flex justify-between">
                <span>Phí vận chuyển:</span>
                <span className="font-medium">
                  {shippingFee > 0 ? formatCurrency(shippingFee) : 'Miễn phí'}
                </span>
              </div>
              {shippingDiscount > 0 && (
                <div className="flex justify-between text-gray-700 dark:text-slate-300">
                  <span>Miễn phí vận chuyển:</span>
                  <span>-{formatCurrency(shippingDiscount)}</span>
                </div>
              )}
              {discount > 0 && (
                <div className="flex justify-between text-gray-700 dark:text-slate-300">
                  <span>Giảm giá voucher:</span>
                  <span>-{formatCurrency(discount)}</span>
                </div>
              )}
              <div className="flex justify-between text-sm font-bold border-t border-black pt-2 mt-2">
                <span>TỔNG THANH TOÁN:</span>
                <span>{formatCurrency(order.totalAmount)}</span>
              </div>
            </div>
          </div>

          <div className="grid grid-cols-3 gap-4 text-center text-xs mt-12 pt-6 border-t border-gray-200 dark:border-slate-700">
            <div>
              <p className="font-bold">Người xuất kho</p>
              <p className="text-[10px] text-gray-500 dark:text-slate-400 italic mt-0.5">(Ký, ghi rõ họ tên)</p>
            </div>
            <div>
              <p className="font-bold">Nhân viên giao hàng</p>
              <p className="text-[10px] text-gray-500 dark:text-slate-400 italic mt-0.5">(Ký, ghi rõ họ tên)</p>
            </div>
            <div>
              <p className="font-bold">Người nhận hàng</p>
              <p className="text-[10px] text-gray-500 dark:text-slate-400 italic mt-0.5">(Ký, ghi rõ họ tên)</p>
            </div>
          </div>
        </section>
      )}

      {mode === 'invoice' && (
        <section className="p-8">
          <header className="border-b-2 border-black pb-4 mb-6">
            <div className="flex justify-between items-start">
              <div>
                <h1 className="text-2xl font-black uppercase tracking-wider">{STORE.name}</h1>
                <p className="text-xs text-gray-600 dark:text-slate-400 mt-1">{STORE.tagline}</p>
                <p className="text-xs text-gray-600 dark:text-slate-400">
                  Hotline: {STORE.hotline} · Website: {STORE.website}
                </p>
              </div>
              <div className="text-right">
                <h2 className="text-lg font-bold uppercase">Hoá đơn bán hàng</h2>
                <p className="font-mono text-sm font-bold mt-1">Số: INV-{order.orderNumber}</p>
                <p className="text-xs text-gray-500 dark:text-slate-400">Ngày xuất: {printedAt}</p>
                <p className="text-xs text-gray-500 dark:text-slate-400">Ngày đặt: {formatDateTime(order.createdAt)}</p>
              </div>
            </div>
          </header>

          <div className="grid grid-cols-2 gap-6 p-4 rounded border border-gray-300 dark:border-slate-700 mb-6 text-xs">
            <div>
              <span className="font-bold text-gray-600 dark:text-slate-400 block uppercase">Người mua hàng:</span>
              <p className="font-bold text-sm mt-1">{order.shippingName}</p>
              <p className="mt-0.5">
                Số điện thoại: <strong>{order.shippingPhone}</strong>
              </p>
              <p className="mt-0.5 leading-relaxed">Địa chỉ: {order.shippingAddress}</p>
            </div>
            <div>
              <span className="font-bold text-gray-600 dark:text-slate-400 block uppercase">Thông tin hoá đơn:</span>
              <p className="mt-1">
                Hình thức thanh toán: <strong>{paymentLabel(order.paymentMethod)}</strong>
              </p>
              <p className="mt-0.5">
                Mã đơn hàng: <span className="font-mono font-bold">#{order.orderNumber}</span>
              </p>
              {order.voucherCode && (
                <p className="mt-0.5">
                  Mã giảm giá: <strong>{order.voucherCode}</strong>
                </p>
              )}
              {order.note && <p className="mt-1 italic text-gray-700 dark:text-slate-300">Ghi chú: {order.note}</p>}
            </div>
          </div>

          <table className="w-full text-xs border border-collapse border-gray-300 dark:border-slate-700 mb-6">
            <thead>
              <tr className="bg-gray-100 dark:bg-slate-900 text-left">
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-10 text-center">STT</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2">Tên hàng</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-20 text-center">SL</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-28 text-right">Đơn giá</th>
                <th className="border border-gray-300 dark:border-slate-700 p-2 w-28 text-right">Thành tiền</th>
              </tr>
            </thead>
            <tbody>
              {order.items.map((item, idx) => (
                <tr key={`${item.bookId ?? item.bookTitle}-${idx}`}>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-center">{idx + 1}</td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 font-medium">{item.bookTitle}</td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-center font-bold">
                    {item.quantity}
                  </td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-right">
                    {formatCurrency(item.unitPrice)}
                  </td>
                  <td className="border border-gray-300 dark:border-slate-700 p-2 text-right font-bold">
                    {formatCurrency(item.subtotal)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          <div className="flex justify-between items-end gap-8">
            <p className="text-[11px] text-gray-600 dark:text-slate-400 max-w-[45%] leading-relaxed">
              Hoá đơn được xuất tự động từ hệ thống, giá trị đối chiếu với đơn hàng{' '}
              <span className="font-mono font-bold">#{order.orderNumber}</span>. Tổng cộng:{' '}
              {totalQuantity} cuốn.
            </p>
            <div className="w-64 space-y-1.5 text-xs">
              <div className="flex justify-between">
                <span>Tổng tiền hàng:</span>
                <span className="font-medium">{formatCurrency(order.subtotal)}</span>
              </div>
              <div className="flex justify-between">
                <span>Phí vận chuyển:</span>
                <span className="font-medium">
                  {shippingFee > 0 ? formatCurrency(shippingFee) : 'Miễn phí'}
                </span>
              </div>
              {shippingDiscount > 0 && (
                <div className="flex justify-between text-gray-700 dark:text-slate-300">
                  <span>Miễn phí vận chuyển:</span>
                  <span>-{formatCurrency(shippingDiscount)}</span>
                </div>
              )}
              {discount > 0 && (
                <div className="flex justify-between text-gray-700 dark:text-slate-300">
                  <span>Giảm giá:</span>
                  <span>-{formatCurrency(discount)}</span>
                </div>
              )}
              <div className="flex justify-between text-sm font-bold border-t border-black pt-2 mt-2">
                <span>TỔNG CỘNG:</span>
                <span>{formatCurrency(order.totalAmount)}</span>
              </div>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-12 text-center text-xs mt-14 pt-6 border-t border-gray-200 dark:border-slate-700">
            <div>
              <p className="font-bold">Người mua hàng</p>
              <p className="text-[10px] text-gray-500 dark:text-slate-400 italic mt-0.5">(Ký, ghi rõ họ tên)</p>
            </div>
            <div>
              <p className="font-bold">Người đại diện bán hàng</p>
              <p className="text-[10px] text-gray-500 dark:text-slate-400 italic mt-0.5">
                (Ký, đóng dấu, ghi rõ họ tên)
              </p>
            </div>
          </div>
        </section>
      )}
    </div>
  )
}
