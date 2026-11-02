import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  MapPin,
  Plus,
  Edit2,
  Trash2,
  CheckCircle2,
  Phone,
  User,
  Navigation,
} from 'lucide-react'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/features/shared/ui/Card.tsx'
import { addressesApi } from '@/api/addresses.ts'
import { errorMessage } from '@/api/client.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import { AddressMapModal } from './AddressMapModal.tsx'
import { useToast } from '@/app/hooks/useToast.ts'
import type { UserAddress } from '@/types/address.ts'

interface AddressBookSectionProps {
  defaultRecipientName?: string
  defaultPhone?: string
}

export function AddressBookSection({
  defaultRecipientName = '',
  defaultPhone = '',
}: AddressBookSectionProps) {
  const queryClient = useQueryClient()
  const toast = useToast()

  const [mapModalOpen, setMapModalOpen] = useState(false)
  const [editingAddress, setEditingAddress] = useState<UserAddress | null>(null)

  const { data: addresses = [], isLoading } = useQuery({
    queryKey: queryKeys.addresses,
    queryFn: addressesApi.list,
  })

  const setDefaultMutation = useMutation({
    mutationFn: addressesApi.setDefault,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
      toast.success('Đã cập nhật địa chỉ giao hàng mặc định')
    },
    onError: (err: unknown) => {
      toast.error('Không thể cập nhật mặc định', errorMessage(err))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: addressesApi.delete,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
      toast.success('Đã xoá địa chỉ')
    },
    onError: (err: unknown) => {
      toast.error('Không thể xoá địa chỉ', errorMessage(err))
    },
  })

  const handleOpenAdd = () => {
    setEditingAddress(null)
    setMapModalOpen(true)
  }

  const handleOpenEdit = (addr: UserAddress) => {
    setEditingAddress(addr)
    setMapModalOpen(true)
  }

  const handleDelete = (id: string) => {
    if (confirm('Bạn có chắc chắn muốn xoá địa chỉ nhận hàng này?')) {
      deleteMutation.mutate(id)
    }
  }

  return (
    <>
      <Card className="rounded-2xl border-border/80 shadow-2xs">
        <CardHeader className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 border-b pb-5">
          <div className="space-y-1">
            <CardTitle className="text-base font-bold flex items-center gap-2">
              <MapPin className="h-5 w-5 text-primary" /> Sổ địa chỉ nhận hàng
            </CardTitle>
            <CardDescription className="text-xs sm:text-sm">
              Quản lý danh sách địa chỉ nhận hàng, ghim toạ độ GPS chính xác để giao hàng nhanh chóng
            </CardDescription>
          </div>
          <Button
            type="button"
            onClick={handleOpenAdd}
            className="rounded-xl h-10 px-4 text-xs sm:text-sm font-semibold gap-1.5 self-start sm:self-auto shrink-0"
          >
            <Plus className="h-4 w-4" /> Thêm địa chỉ mới
          </Button>
        </CardHeader>

        <CardContent className="pt-6">
          {isLoading ? (
            <div className="py-8 text-center text-sm text-muted-foreground">
              Đang tải danh sách địa chỉ...
            </div>
          ) : addresses.length === 0 ? (
            <div className="py-10 text-center space-y-3">
              <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-primary/10 text-primary">
                <MapPin className="h-7 w-7" />
              </div>
              <div className="space-y-1 max-w-sm mx-auto">
                <p className="font-semibold text-foreground text-sm">Chưa có địa chỉ nhận hàng</p>
                <p className="text-xs text-muted-foreground">
                  Thêm địa chỉ giao hàng và ghim vị trí bản đồ như Shopee để đặt sách dễ dàng và tiện lợi
                </p>
              </div>
              <Button onClick={handleOpenAdd} variant="outline" className="rounded-xl text-xs font-semibold h-9 px-4">
                <Plus className="mr-1.5 h-3.5 w-3.5" /> Thêm địa chỉ ngay
              </Button>
            </div>
          ) : (
            <div className="grid gap-4 md:grid-cols-2">
              {addresses.map((addr) => (
                <div
                  key={addr.id}
                  className="relative rounded-2xl border border-border/70 bg-card p-5 space-y-3 transition-all hover:border-border hover:shadow-xs flex flex-col justify-between"
                >
                  <div className="space-y-2">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2 font-semibold text-sm text-foreground">
                        <User className="h-4 w-4 text-muted-foreground" />
                        <span>{addr.recipientName}</span>
                      </div>
                      {addr.isDefault && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/10 px-2.5 py-0.5 text-[11px] font-semibold text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                          <CheckCircle2 className="h-3 w-3" /> Mặc định
                        </span>
                      )}
                    </div>

                    <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                      <Phone className="h-3.5 w-3.5 text-muted-foreground" />
                      <span>{addr.phone}</span>
                    </div>

                    <p className="text-xs sm:text-sm text-foreground/90 font-medium leading-relaxed">
                      {addr.fullAddress || addr.detailAddress}
                    </p>

                    {addr.latitude && addr.longitude && (
                      <div className="flex items-center gap-1 text-[11px] text-muted-foreground font-mono">
                        <Navigation className="h-3 w-3 text-primary" />
                        <span>GPS: {addr.latitude.toFixed(5)}, {addr.longitude.toFixed(5)}</span>
                      </div>
                    )}
                  </div>

                  <div className="flex items-center justify-between border-t border-border/40 pt-3 text-xs">
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => handleOpenEdit(addr)}
                        className="inline-flex items-center gap-1 text-primary hover:underline font-medium"
                      >
                        <Edit2 className="h-3.5 w-3.5" /> Sửa
                      </button>

                      {!addr.isDefault && (
                        <>
                          <span className="text-muted-foreground/30">•</span>
                          <button
                            type="button"
                            onClick={() => handleDelete(addr.id)}
                            className="inline-flex items-center gap-1 text-destructive/80 hover:text-destructive transition-colors"
                          >
                            <Trash2 className="h-3.5 w-3.5" /> Xoá
                          </button>
                        </>
                      )}
                    </div>

                    {!addr.isDefault && (
                      <button
                        type="button"
                        onClick={() => setDefaultMutation.mutate(addr.id)}
                        className="rounded-lg border border-border px-2.5 py-1 text-[11px] font-medium text-muted-foreground hover:bg-accent hover:text-foreground transition-all"
                      >
                        Đặt làm mặc định
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </CardContent>
      </Card>

      {mapModalOpen && (
        <AddressMapModal
          open={mapModalOpen}
          onClose={() => setMapModalOpen(false)}
          addressToEdit={editingAddress}
          defaultRecipientName={defaultRecipientName}
          defaultPhone={defaultPhone}
          onSaved={() => {
            void queryClient.invalidateQueries({ queryKey: queryKeys.addresses })
          }}
        />
      )}
    </>
  )
}
