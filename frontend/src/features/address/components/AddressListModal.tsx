import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { MapPin, Plus, Check, Edit2, Trash2, Phone, User } from 'lucide-react'
import { Dialog } from '@/features/shared/ui/Dialog.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { addressesApi } from '@/api/addresses.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { AddressMapModal } from './AddressMapModal.tsx'
import { useToast } from '@/app/hooks/useToast.ts'
import { cn } from '@/lib/utils.ts'
import type { UserAddress } from '@/types/address.ts'

interface AddressListModalProps {
  open: boolean
  onClose: () => void
  onSelectAddress: (address: UserAddress) => void
  selectedAddressId?: string
  defaultRecipientName?: string
  defaultPhone?: string
}

export function AddressListModal({
  open,
  onClose,
  onSelectAddress,
  selectedAddressId,
  defaultRecipientName,
  defaultPhone,
}: AddressListModalProps) {
  const queryClient = useQueryClient()
  const toast = useToast()

  const [mapModalOpen, setMapModalOpen] = useState(false)
  const [editingAddress, setEditingAddress] = useState<UserAddress | null>(null)
  const [chosenId, setChosenId] = useState<string | undefined>(selectedAddressId)

  const { data: addresses = [], isLoading } = useQuery({
    queryKey: queryKeys.addresses,
    queryFn: addressesApi.list,
    enabled: open,
  })

  const setDefaultMutation = useMutation({
    mutationFn: addressesApi.setDefault,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
      toast.success('Đã cập nhật địa chỉ mặc định')
    },
  })

  const deleteMutation = useMutation({
    mutationFn: addressesApi.delete,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
      toast.success('Đã xoá địa chỉ')
    },
  })

  const handleOpenAdd = () => {
    setEditingAddress(null)
    setMapModalOpen(true)
  }

  const handleOpenEdit = (addr: UserAddress, e: React.MouseEvent) => {
    e.stopPropagation()
    setEditingAddress(addr)
    setMapModalOpen(true)
  }

  const handleDelete = (id: string, e: React.MouseEvent) => {
    e.stopPropagation()
    if (confirm('Bạn có chắc chắn muốn xoá địa chỉ này không?')) {
      deleteMutation.mutate(id)
    }
  }

  const handleConfirmChoice = () => {
    const found = addresses.find((a) => a.id === (chosenId || selectedAddressId))
    if (found) {
      onSelectAddress(found)
      onClose()
    } else {
      toast.error('Vui lòng chọn một địa chỉ nhận hàng')
    }
  }

  return (
    <>
      <Dialog
        open={open}
        onClose={onClose}
        className="max-w-2xl sm:rounded-2xl"
        title="Địa chỉ nhận hàng của tôi"
        description="Chọn địa chỉ đã lưu hoặc thêm địa chỉ mới để nhận sách thuận tiện"
      >
        <div className="flex items-center justify-between pb-3 border-b border-border/60">
          <p className="text-xs text-muted-foreground font-medium">
            {addresses.length > 0 ? `Danh sách ${addresses.length} địa chỉ đã lưu` : 'Chưa có địa chỉ nào'}
          </p>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={handleOpenAdd}
            className="rounded-xl gap-1.5 text-xs font-semibold h-8.5"
          >
            <Plus className="h-3.5 w-3.5" /> Thêm địa chỉ mới
          </Button>
        </div>

        <div className="space-y-3 py-3 max-h-[55vh] overflow-y-auto pr-1">
          {isLoading ? (
            <div className="text-center py-8 text-sm text-muted-foreground">Đang tải danh sách địa chỉ...</div>
          ) : addresses.length === 0 ? (
            <div className="text-center py-10 space-y-3">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-primary/10 text-primary">
                <MapPin className="h-6 w-6" />
              </div>
              <p className="text-sm font-medium text-foreground">Bạn chưa có địa chỉ nhận hàng nào đã lưu</p>
              <p className="text-xs text-muted-foreground">Hãy thêm địa chỉ để thanh toán nhanh chóng hơn trong những lần sau</p>
              <Button onClick={handleOpenAdd} className="rounded-xl h-10 text-xs font-semibold px-4">
                <Plus className="mr-1.5 h-4 w-4" /> Thêm địa chỉ ngay
              </Button>
            </div>
          ) : (
            addresses.map((addr) => {
              const isSelected = (chosenId || selectedAddressId) === addr.id
              return (
                <div
                  key={addr.id}
                  onClick={() => setChosenId(addr.id)}
                  className={cn(
                    'relative rounded-xl border p-4 cursor-pointer transition-all duration-200 flex items-start gap-3.5',
                    isSelected
                      ? 'border-primary bg-primary/[0.03] shadow-xs ring-1 ring-primary/20'
                      : 'border-border/70 hover:border-border hover:bg-muted/30',
                  )}
                >
                  <input
                    type="radio"
                    name="selected_address"
                    checked={isSelected}
                    onChange={() => setChosenId(addr.id)}
                    className="mt-1 h-4 w-4 accent-primary text-primary border-border focus:ring-primary/20"
                  />

                  <div className="flex-1 min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-semibold text-sm text-foreground flex items-center gap-1.5">
                        <User className="h-3.5 w-3.5 text-muted-foreground" />
                        {addr.recipientName}
                      </span>
                      <span className="text-muted-foreground text-xs">|</span>
                      <span className="text-xs text-muted-foreground flex items-center gap-1">
                        <Phone className="h-3.5 w-3.5 text-muted-foreground" />
                        {addr.phone}
                      </span>
                      {addr.isDefault && (
                        <span className="rounded-md bg-emerald-500/10 px-2 py-0.5 text-[11px] font-semibold text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                          Mặc định
                        </span>
                      )}
                    </div>

                    <p className="text-xs sm:text-sm text-foreground/90 font-medium leading-relaxed">
                      {addr.fullAddress || addr.detailAddress}
                    </p>

                    <div className="flex items-center gap-3 pt-1 text-xs">
                      <button
                        type="button"
                        onClick={(e) => handleOpenEdit(addr, e)}
                        className="text-primary hover:underline font-medium inline-flex items-center gap-1"
                      >
                        <Edit2 className="h-3 w-3" /> Chỉnh sửa
                      </button>

                      {!addr.isDefault && (
                        <>
                          <span className="text-muted-foreground/40">•</span>
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation()
                              setDefaultMutation.mutate(addr.id)
                            }}
                            className="text-muted-foreground hover:text-foreground transition-colors"
                          >
                            Thiết lập mặc định
                          </button>
                          <span className="text-muted-foreground/40">•</span>
                          <button
                            type="button"
                            onClick={(e) => handleDelete(addr.id, e)}
                            className="text-destructive/80 hover:text-destructive transition-colors inline-flex items-center gap-0.5"
                          >
                            <Trash2 className="h-3 w-3" /> Xoá
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                </div>
              )
            })
          )}
        </div>

        {addresses.length > 0 && (
          <div className="flex items-center justify-end gap-2 border-t pt-4 mt-2">
            <Button type="button" variant="outline" onClick={onClose} className="rounded-xl h-10 px-4 text-xs font-semibold">
              Đóng
            </Button>
            <Button
              type="button"
              onClick={handleConfirmChoice}
              className="rounded-xl h-10 px-6 text-xs font-semibold"
            >
              <Check className="mr-1.5 h-4 w-4" /> Xác nhận địa chỉ này
            </Button>
          </div>
        )}
      </Dialog>

      {mapModalOpen && (
        <AddressMapModal
          open={mapModalOpen}
          onClose={() => setMapModalOpen(false)}
          addressToEdit={editingAddress}
          defaultRecipientName={defaultRecipientName}
          defaultPhone={defaultPhone}
          onSaved={(newAddr) => {
            void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
            setChosenId(newAddr.id)
            onSelectAddress(newAddr)
          }}
        />
      )}
    </>
  )
}
