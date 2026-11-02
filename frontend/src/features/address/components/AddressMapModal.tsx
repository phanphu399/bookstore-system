import { useEffect, useRef, useState, type FormEvent } from 'react'
import { createPortal } from 'react-dom'
import L from 'leaflet'
import {
  MapPin,
  Search,
  Navigation,
  Loader2,
  Check,
  Building,
  User,
  Phone,
  X,
} from 'lucide-react'
import { Input } from '@/features/shared/ui/Input.tsx'
import { Button } from '@/features/shared/ui/Button.tsx'
import { Field } from '@/features/shared/ui/Field.tsx'
import { useToast } from '@/app/hooks/useToast.ts'
import {
  searchAddressOsm,
  reverseGeocodeOsm,
  type LocationSuggestion,
} from '@/features/address/services/osmLocation.ts'
import { addressesApi } from '@/api/addresses.ts'
import { errorMessage } from '@/api/client.ts'
import type { UserAddress, CreateAddressDto } from '@/types/address.ts'

interface AddressMapModalProps {
  open: boolean
  onClose: () => void
  addressToEdit?: UserAddress | null
  onSaved: (address: UserAddress) => void
  defaultRecipientName?: string
  defaultPhone?: string
  /**
   * 'book' (mặc định): form đầy đủ (thêm/chỉnh sửa trong sổ địa chỉ, cần đăng nhập).
   * 'checkout': chỉ chọn vị trí giao hàng — ẩn họ tên/SĐT/đặt mặc định vì form thanh
   * toán đã có sẵn các ô đó; không gọi API lưu (khách vãng lai không có tài khoản).
   */
  mode?: 'book' | 'checkout'
}

const DEFAULT_CENTER = { lat: 10.0341, lng: 105.7845 } // Mặc định TP. Cần Thơ

/** Bán kính sai số GPS (m) → mức zoom đủ nhìn "đúng chỗ" ở mức tương ứng. */
function zoomForAccuracy(accuracy: number | null): number {
  if (accuracy == null) return 17
  if (accuracy <= 25) return 19
  if (accuracy <= 60) return 18
  if (accuracy <= 150) return 17
  if (accuracy <= 500) return 16
  if (accuracy <= 2000) return 15
  return 13
}

/** Hiển thị sai số GPS cho con người đọc: "±8 m" hoặc "±1.2 km". */
function formatAccuracy(meters: number): string {
  if (meters >= 1000) return `±${(meters / 1000).toFixed(meters >= 10_000 ? 0 : 1)} km`
  return `±${Math.round(meters)} m`
}

function createPinIcon() {
  return L.divIcon({
    className: 'custom-leaflet-pin',
    html: `
      <div style="position: relative; width: 38px; height: 46px; transform: translate(-50%, -100%); cursor: grab;">
        <svg viewBox="0 0 24 24" width="38" height="46" fill="none" xmlns="http://www.w3.org/2000/svg" style="filter: drop-shadow(0 4px 6px rgba(0,0,0,0.35));">
          <path d="M12 0C7.58 0 4 3.58 4 8c0 5.25 7.15 13.34 7.45 13.68.3.34.8.34 1.1 0C12.85 21.34 20 13.25 20 8c0-4.42-3.58-8-8-8z" fill="#e11d48"/>
          <circle cx="12" cy="8" r="3.2" fill="#ffffff"/>
        </svg>
        <div style="position: absolute; bottom: 0; left: 50%; width: 14px; height: 5px; background: rgba(0,0,0,0.3); border-radius: 50%; transform: translateX(-50%); filter: blur(1.5px);"></div>
      </div>
    `,
    iconSize: [0, 0],
    iconAnchor: [0, 0],
  })
}

export function AddressMapModal({
  open,
  onClose,
  addressToEdit,
  onSaved,
  defaultRecipientName = '',
  defaultPhone = '',
  mode = 'book',
}: AddressMapModalProps) {
  const toast = useToast()
  const isCheckout = mode === 'checkout'

  // Form states
  const [recipientName, setRecipientName] = useState('')
  const [phone, setPhone] = useState('')
  const [province, setProvince] = useState('')
  const [district, setDistrict] = useState('')
  const [ward, setWard] = useState('')
  const [detailAddress, setDetailAddress] = useState('')
  const [fullAddress, setFullAddress] = useState('')
  const [isDefault, setIsDefault] = useState(false)
  const [coords, setCoords] = useState<{ lat: number; lng: number }>(DEFAULT_CENTER)

  // Map and search states
  const [searchQuery, setSearchQuery] = useState('')
  const [isSearching, setIsSearching] = useState(false)
  const [suggestions, setSuggestions] = useState<LocationSuggestion[]>([])
  const [showSuggestions, setShowSuggestions] = useState(false)
  const [isGeocoding, setIsGeocoding] = useState(false)
  const [isLocatingUser, setIsLocatingUser] = useState(false)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})

  // Leaflet references
  const mapContainerRef = useRef<HTMLDivElement | null>(null)
  const mapInstanceRef = useRef<L.Map | null>(null)
  const markerRef = useRef<L.Marker | null>(null)
  const searchTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const abortControllerRef = useRef<AbortController | null>(null)

  // Độ chính xác GPS (bán kính sai số, mét) — hiển thị cho người dùng biết vị
  // trí vừa lấy "đúng tới đâu" thay vì đặt ghim như thể chính xác tuyệt đối.
  const [gpsAccuracy, setGpsAccuracy] = useState<number | null>(null)
  const gpsAccuracyRef = useRef<number | null>(null)
  const accuracyCircleRef = useRef<L.Circle | null>(null)
  // Bản mới nhất của `coords` cho các effect chỉ chạy theo `open` (map init).
  const coordsRef = useRef(coords)
  useEffect(() => {
    coordsRef.current = coords
    gpsAccuracyRef.current = gpsAccuracy
  }, [coords, gpsAccuracy])

  // watchPosition + timer dò GPS (dừng khi xong/đóng form/unmount).
  const watchIdRef = useRef<number | null>(null)
  const watchStopTimerRef = useRef<number | null>(null)
  useEffect(() => {
    return () => {
      if (watchIdRef.current != null) {
        navigator.geolocation.clearWatch(watchIdRef.current)
        watchIdRef.current = null
      }
      if (watchStopTimerRef.current) {
        window.clearTimeout(watchStopTimerRef.current)
        watchStopTimerRef.current = null
      }
    }
  }, [open])

  // ESC key listener
  useEffect(() => {
    if (!open) return
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', handleKeyDown)
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = prevOverflow
    }
  }, [open, onClose])

  // Reset/populate form when dialog opens
  useEffect(() => {
    if (!open) return

    if (addressToEdit) {
      setRecipientName(addressToEdit.recipientName)
      setPhone(addressToEdit.phone)
      setProvince(addressToEdit.province || '')
      setDistrict(addressToEdit.district || '')
      setWard(addressToEdit.ward || '')
      setDetailAddress(addressToEdit.detailAddress)
      setFullAddress(addressToEdit.fullAddress)
      setIsDefault(addressToEdit.isDefault)
      if (addressToEdit.latitude && addressToEdit.longitude) {
        const savedCoords = { lat: addressToEdit.latitude, lng: addressToEdit.longitude }
        setCoords(savedCoords)
        coordsRef.current = savedCoords
      }
    } else {
      setRecipientName(defaultRecipientName)
      setPhone(defaultPhone)
      setProvince('')
      setDistrict('')
      setWard('')
      setDetailAddress('')
      setFullAddress('')
      setIsDefault(false)
      // Tự động thử lấy GPS vị trí hiện tại (im lặng — không toast khi mở form).
      requestCurrentPosition({ silent: true })
    }
    // Mỗi lần mở form coi như chưa có fix GPS; vùng sai số cũ không còn giá trị.
    setGpsAccuracy(null)
    gpsAccuracyRef.current = null
    setErrors({})
    setSearchQuery('')
    setSuggestions([])
    setShowSuggestions(false)
  // Cố ý không đưa requestCurrentPosition vào deps: định danh hàm đổi mỗi
    // render nên thêm vào sẽ khiến effect reset form chạy lại liên tục.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, addressToEdit, defaultRecipientName, defaultPhone])

  // Initialize Leaflet Map
  useEffect(() => {
    if (!open) return

    const timer = setTimeout(() => {
      if (!mapContainerRef.current) return

      if (mapInstanceRef.current) {
        mapInstanceRef.current.remove()
        mapInstanceRef.current = null
      }

      const initialCenter = [coordsRef.current.lat, coordsRef.current.lng] as [number, number]
      const map = L.map(mapContainerRef.current, {
        zoomControl: false,
        attributionControl: false,
      }).setView(initialCenter, 15)

      L.control.zoom({ position: 'bottomright' }).addTo(map)

      // OpenStreetMap Tile Layer
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
      }).addTo(map)

      const pinIcon = createPinIcon()
      const marker = L.marker(initialCenter, {
        icon: pinIcon,
        draggable: true,
      }).addTo(map)

      // Drag event
      marker.on('dragend', () => {
        const position = marker.getLatLng()
        setCoords({ lat: position.lat, lng: position.lng })
        clearGpsAccuracy()
        updateLocationByCoords(position.lat, position.lng)
      })

      // Click map event
      map.on('click', (e) => {
        marker.setLatLng(e.latlng)
        setCoords({ lat: e.latlng.lat, lng: e.latlng.lng })
        clearGpsAccuracy()
        updateLocationByCoords(e.latlng.lat, e.latlng.lng)
      })

      mapInstanceRef.current = map
      markerRef.current = marker

      // Tô lại vùng sai số nếu GPS đã có fix trước khi bản đồ kịp dựng.
      setAccuracyCircle(initialCenter[0], initialCenter[1], gpsAccuracyRef.current)

      // Ensure proper calculation of dimensions
      map.invalidateSize()
      setTimeout(() => map.invalidateSize(), 300)
    }, 150)

    return () => {
      clearTimeout(timer)
      if (mapInstanceRef.current) {
        mapInstanceRef.current.remove()
        mapInstanceRef.current = null
      }
      markerRef.current = null
      accuracyCircleRef.current = null
    }
    // Chỉ dựng bản đồ theo lần mở; mọi cập nhật sau đi qua ref (marker/coords).
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])

  // Reverse geocoding helper
  const updateLocationByCoords = async (lat: number, lng: number) => {
    setIsGeocoding(true)
    if (abortControllerRef.current) {
      abortControllerRef.current.abort()
    }
    abortControllerRef.current = new AbortController()

    try {
      const res = await reverseGeocodeOsm(lat, lng, abortControllerRef.current.signal)
      if (res) {
        if (res.province) setProvince(res.province)
        if (res.district) setDistrict(res.district)
        if (res.ward) setWard(res.ward)
        if (res.road) setDetailAddress(res.road)
        setFullAddress(res.displayName)
      }
    } catch {
      // Ignored
    } finally {
      setIsGeocoding(false)
    }
  }

  // Handle Autocomplete Search
  const handleSearchChange = (query: string) => {
    setSearchQuery(query)
    if (searchTimeoutRef.current) clearTimeout(searchTimeoutRef.current)

    if (query.trim().length < 2) {
      setSuggestions([])
      setShowSuggestions(false)
      setIsSearching(false)
      return
    }

    setIsSearching(true)
    searchTimeoutRef.current = setTimeout(async () => {
      try {
        const list = await searchAddressOsm(query)
        setSuggestions(list)
        setShowSuggestions(true)
      } catch {
        setSuggestions([])
      } finally {
        setIsSearching(false)
      }
    }, 350)
  }

  // User selects an address suggestion
  const handleSelectSuggestion = (s: LocationSuggestion) => {
    setSearchQuery('')
    setShowSuggestions(false)
    setCoords({ lat: s.lat, lng: s.lon })
    clearGpsAccuracy()

    if (s.province) setProvince(s.province)
    if (s.district) setDistrict(s.district)
    if (s.ward) setWard(s.ward)
    if (s.road) setDetailAddress(s.road)
    setFullAddress(s.displayName)

    if (mapInstanceRef.current && markerRef.current) {
      mapInstanceRef.current.flyTo([s.lat, s.lon], 16, { animate: true, duration: 1 })
      markerRef.current.setLatLng([s.lat, s.lon])
    }
  }

  // Vẽ/cập nhật vòng tròn bán kính sai số quanh vị trí đang chọn.
  const setAccuracyCircle = (lat: number, lng: number, accuracy: number | null) => {
    const map = mapInstanceRef.current
    if (!map) return
    if (accuracy == null || accuracy <= 0) {
      if (accuracyCircleRef.current) {
        map.removeLayer(accuracyCircleRef.current)
        accuracyCircleRef.current = null
      }
      return
    }
    if (accuracyCircleRef.current) {
      accuracyCircleRef.current.setLatLng([lat, lng])
      accuracyCircleRef.current.setRadius(accuracy)
    } else {
      accuracyCircleRef.current = L.circle([lat, lng], {
        radius: accuracy,
        color: '#2563eb',
        weight: 1,
        fillColor: '#3b82f6',
        fillOpacity: 0.12,
      }).addTo(map)
    }
  }

  /** Bỏ thông tin sai số GPS khi người dùng tự đặt ghim (chính xác hơn GPS). */
  const clearGpsAccuracy = () => {
    setGpsAccuracy(null)
    gpsAccuracyRef.current = null
    setAccuracyCircle(coordsRef.current.lat, coordsRef.current.lng, null)
  }

  /** Đặt ghim + vòng sai số theo một fix GPS (không toast, không geocode). */
  const placeGpsFix = (lat: number, lng: number, accuracy: number | null, fly: boolean) => {
    const next = { lat, lng }
    setCoords(next)
    coordsRef.current = next
    setGpsAccuracy(accuracy)
    gpsAccuracyRef.current = accuracy

    if (mapInstanceRef.current && markerRef.current) {
      if (fly) {
        mapInstanceRef.current.flyTo([lat, lng], zoomForAccuracy(accuracy), {
          animate: true,
          duration: 1,
        })
      }
      markerRef.current.setLatLng([lat, lng])
      setAccuracyCircle(lat, lng, accuracy)
    }
  }

  /** Dừng watchPosition + timer (khi xong, khi đóng form hoặc unmount). */
  const stopGeolocationWatch = () => {
    if (watchIdRef.current != null) {
      navigator.geolocation.clearWatch(watchIdRef.current)
      watchIdRef.current = null
    }
    if (watchStopTimerRef.current) {
      window.clearTimeout(watchStopTimerRef.current)
      watchStopTimerRef.current = null
    }
  }

  /** Kết thúc dò GPS: đọc địa chỉ từ toạ độ cuối và báo kết quả cho người dùng. */
  const finalizeGps = (opts: { silent?: boolean }) => {
    const current = coordsRef.current
    void updateLocationByCoords(current.lat, current.lng)
    if (opts.silent) return

    const accuracy = gpsAccuracyRef.current
    if (accuracy != null && accuracy > 150) {
      toast.toast({
        title: 'Đã lấy vị trí nhưng sai số lớn',
        description: `Vị trí có thể lệch trong bán kính ${formatAccuracy(accuracy)}. Hãy kéo ghim đỏ tới đúng cửa nhà rồi kiểm tra lại địa chỉ.`,
      })
    } else {
      toast.success(
        'Đã lấy vị trí hiện tại',
        accuracy != null ? `Độ chính xác ${formatAccuracy(accuracy)}` : undefined,
      )
    }
  }

  /**
   * Lấy vị trí GPS chính xác cao: theo dõi liên tục (watchPosition) tối đa 12 giây
   * và chỉ nhận fix tốt hơn — GPS thường trả fix đầu rất thô (lệch hàng trăm mét)
   * rồi chính xác dần; ngừng sớm khi sai số ≤ 20 m. Không dùng cache
   * (`maximumAge: 0`) vì toạ độ nhớ sẵn là nguồn sai số lớn nhất trên điện thoại.
   */
  const requestCurrentPosition = (opts: { silent?: boolean } = {}) => {
    if (!navigator.geolocation) {
      if (!opts.silent) toast.error('Trình duyệt không hỗ trợ định vị GPS')
      return
    }

    stopGeolocationWatch()
    setIsLocatingUser(true)

    let bestAccuracy = Number.POSITIVE_INFINITY
    let gotFix = false
    let flew = false
    let finished = false

    const finish = (showSummary: boolean) => {
      if (finished) return
      finished = true
      stopGeolocationWatch()
      setIsLocatingUser(false)
      if (gotFix) {
        finalizeGps({ silent: opts.silent || !showSummary })
      } else if (!opts.silent) {
        toast.error(
          'Không thể lấy vị trí hiện tại',
          'Thiết bị chưa trả về toạ độ. Vui lòng kiểm tra quyền truy cập vị trí.',
        )
      }
    }

    // Chốt thời gian: dù chưa đủ chính xác cũng dừng sau 12 giây để không treo nút.
    watchStopTimerRef.current = window.setTimeout(() => finish(true), 12_000)

    watchIdRef.current = navigator.geolocation.watchPosition(
      (pos) => {
        const rawAccuracy = pos.coords.accuracy
        const accuracy = Number.isFinite(rawAccuracy) && rawAccuracy > 0 ? rawAccuracy : null
        gotFix = true

        // watchPosition trả về nhiều fix; chỉ nhận khi tốt hơn fix đang có.
        const metric = accuracy ?? Number.POSITIVE_INFINITY
        if (metric < bestAccuracy) {
          bestAccuracy = metric
          placeGpsFix(pos.coords.latitude, pos.coords.longitude, accuracy, !flew)
          flew = true
        }
        if (accuracy != null && accuracy <= 20) finish(true)
      },
      (err) => {
        // Lỗi chỉ có ý nghĩa khi chưa từng có fix nào (có fix rồi để timer kết thúc).
        if (gotFix || finished) return
        finished = true
        stopGeolocationWatch()
        setIsLocatingUser(false)
        if (!opts.silent) {
          toast.error(
            'Không thể lấy vị trí hiện tại',
            err.message || 'Vui lòng kiểm tra quyền truy cập vị trí',
          )
        }
      },
      { enableHighAccuracy: true, timeout: 12_000, maximumAge: 0 },
    )
  }

  // Validate and submit
  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    const nextErrors: Record<string, string> = {}

    // Ở chế độ checkout chỉ có địa chỉ — form thanh toán đã nhập họ tên/SĐT rồi.
    if (!isCheckout) {
      if (!recipientName.trim()) nextErrors.recipientName = 'Vui lòng nhập họ tên người nhận'
      if (!phone.trim()) {
        nextErrors.phone = 'Vui lòng nhập số điện thoại'
      } else if (!/^(0|\+84)(3|5|7|8|9)[0-9]{8}$/.test(phone.trim())) {
        nextErrors.phone = 'Số điện thoại di động Việt Nam không hợp lệ (10 số, đầu 03/05/07/08/09)'
      }
    }
    if (!detailAddress.trim()) {
      nextErrors.detailAddress = 'Vui lòng nhập số nhà, tên đường'
    }

    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors)
      return
    }

    const calculatedFull =
      fullAddress.trim() ||
      [detailAddress.trim(), ward.trim(), district.trim(), province.trim()]
        .filter(Boolean)
        .join(', ')

    setIsSubmitting(true)
    try {
      const payload: CreateAddressDto = {
        recipientName: recipientName.trim(),
        phone: phone.trim(),
        province: province.trim() || null,
        district: district.trim() || null,
        ward: ward.trim() || null,
        detailAddress: detailAddress.trim(),
        fullAddress: calculatedFull,
        latitude: coords.lat,
        longitude: coords.lng,
        isDefault,
      }

      if (isCheckout) {
        // Chỉ trả địa chỉ vừa chọn về form thanh toán — không ghi vào sổ địa chỉ.
        const now = new Date().toISOString()
        onSaved({
          id: addressToEdit?.id ?? `local-${Date.now()}`,
          recipientName: defaultRecipientName.trim() || addressToEdit?.recipientName || '',
          phone: defaultPhone.trim() || addressToEdit?.phone || '',
          province: payload.province,
          district: payload.district,
          ward: payload.ward,
          detailAddress: payload.detailAddress,
          fullAddress: payload.fullAddress ?? calculatedFull,
          latitude: payload.latitude ?? null,
          longitude: payload.longitude ?? null,
          isDefault: addressToEdit?.isDefault ?? false,
          createdAt: addressToEdit?.createdAt ?? now,
          updatedAt: now,
        })
        onClose()
        return
      }

      let saved: UserAddress
      if (addressToEdit) {
        saved = await addressesApi.update(addressToEdit.id, payload)
        toast.success('Đã cập nhật địa chỉ thành công')
      } else {
        saved = await addressesApi.create(payload)
        toast.success('Đã lưu địa chỉ nhận hàng mới')
      }

      onSaved(saved)
      onClose()
    } catch (err: unknown) {
      toast.error('Lỗi khi lưu địa chỉ', errorMessage(err))
    } finally {
      setIsSubmitting(false)
    }
  }

  if (!open) return null

  return createPortal(
    <div className="fixed inset-0 z-[100] flex items-center justify-center p-3 sm:p-5">
      {/* Backdrop */}
      <div
        className="fixed inset-0 bg-black/60 backdrop-blur-xs transition-opacity duration-200"
        onClick={onClose}
      />

      {/* Modal Dialog Card */}
      <div className="relative z-10 flex flex-col w-full max-w-4xl max-h-[92vh] rounded-2xl border border-border/80 bg-background shadow-2xl overflow-hidden animate-in fade-in zoom-in-95 duration-200">
        {/* Header */}
        <div className="flex items-center justify-between px-5 py-3.5 border-b bg-card shrink-0">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-red-500/10 text-red-600 dark:text-red-400">
              <MapPin className="h-5 w-5" />
            </div>
            <div>
              <h3 className="font-bold text-base text-foreground leading-snug">
                {isCheckout
                  ? 'Chọn vị trí giao hàng'
                  : addressToEdit
                    ? 'Chỉnh sửa địa chỉ nhận hàng'
                    : 'Thêm địa chỉ nhận hàng mới'}
              </h3>
              <p className="text-xs text-muted-foreground">
                {isCheckout
                  ? 'Kéo ghim đỏ hoặc nhập địa chỉ để chọn chính xác nơi shipper giao sách'
                  : 'Gõ tìm kiếm địa chỉ hoặc kéo ghim trên bản đồ để chọn vị trí giao hàng chính xác'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-muted-foreground hover:bg-muted hover:text-foreground transition-colors"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Content Body */}
        <form onSubmit={handleSubmit} className="flex flex-col flex-1 min-h-0">
          <div className="grid grid-cols-1 lg:grid-cols-12 flex-1 min-h-0 overflow-y-auto">
            {/* CỘT BẢN ĐỒ (7 cột trên Desktop) */}
            <div className="relative lg:col-span-7 bg-muted/30 border-b lg:border-b-0 lg:border-r h-[340px] sm:h-[400px] lg:h-full min-h-[340px]">
              {/* Floating Search Bar */}
              <div className="absolute top-3 left-3 right-3 z-[35]">
                <div className="relative shadow-md rounded-xl">
                  <Input
                    value={searchQuery}
                    onChange={(e) => handleSearchChange(e.target.value)}
                    placeholder="Tìm số nhà, đường, toà nhà, phường/xã..."
                    className="pl-9 pr-9 h-10 bg-background/95 backdrop-blur-md rounded-xl border border-border text-xs sm:text-sm font-medium focus:ring-2 focus:ring-primary/30"
                  />
                  <Search className="absolute left-3 top-3 h-4 w-4 text-muted-foreground" />
                  {isSearching ? (
                    <Loader2 className="absolute right-3 top-3 h-4 w-4 animate-spin text-primary" />
                  ) : searchQuery ? (
                    <button
                      type="button"
                      onClick={() => {
                        setSearchQuery('')
                        setSuggestions([])
                        setShowSuggestions(false)
                      }}
                      className="absolute right-3 top-3 text-muted-foreground hover:text-foreground"
                    >
                      <X className="h-4 w-4" />
                    </button>
                  ) : null}
                </div>

                {/* Suggestions Dropdown */}
                {showSuggestions && suggestions.length > 0 && (
                  <div className="absolute top-full left-0 right-0 mt-1 max-h-56 overflow-y-auto rounded-xl border bg-background/98 backdrop-blur-md p-1.5 shadow-xl z-50 divide-y divide-border/40">
                    {suggestions.map((item, idx) => (
                      <button
                        key={idx}
                        type="button"
                        onClick={() => handleSelectSuggestion(item)}
                        className="w-full text-left px-3 py-2 text-xs sm:text-sm hover:bg-accent rounded-lg flex items-start gap-2.5 transition-colors"
                      >
                        <MapPin className="h-4 w-4 text-red-500 shrink-0 mt-0.5" />
                        <div className="min-w-0 flex-1">
                          <p className="font-semibold text-foreground line-clamp-1">
                            {item.road || item.displayName.split(',')[0]}
                          </p>
                          <p className="text-xs text-muted-foreground line-clamp-1">{item.displayName}</p>
                        </div>
                      </button>
                    ))}
                  </div>
                )}
              </div>

              {/* Leaflet Map Div */}
              <div ref={mapContainerRef} className="w-full h-full" />

              {/* Bottom Buttons & Hints */}
              <div className="absolute bottom-3 left-3 right-3 z-[35] flex items-center justify-between pointer-events-none gap-2">
                <button
                  type="button"
                  onClick={() => requestCurrentPosition()}
                  disabled={isLocatingUser}
                  className="pointer-events-auto flex items-center gap-1.5 bg-background/95 backdrop-blur-md hover:bg-accent border border-border shadow-md px-3 py-1.5 rounded-xl text-xs font-semibold text-foreground transition-all active:scale-95 disabled:opacity-50"
                  title="Lấy vị trí GPS hiện tại"
                >
                  {isLocatingUser ? (
                    <Loader2 className="h-4 w-4 animate-spin text-primary" />
                  ) : (
                    <Navigation className="h-4 w-4 text-primary" />
                  )}
                  <span>Vị trí hiện tại</span>
                </button>

                <div className="bg-background/90 backdrop-blur-md border border-border shadow-md px-2.5 py-1.5 rounded-xl text-[11px] text-muted-foreground flex items-center gap-1.5">
                  {gpsAccuracy != null && (
                    <span
                      className="hidden sm:inline-flex items-center gap-1 font-semibold text-primary"
                      title="Bán kính sai số quanh vị trí GPS (vòng xanh trên bản đồ)"
                    >
                      <span className="inline-block h-2 w-2 rounded-full border border-primary/70 bg-primary/20" />
                      {formatAccuracy(gpsAccuracy)}
                    </span>
                  )}
                  {isGeocoding ? (
                    <>
                      <Loader2 className="h-3 w-3 animate-spin text-primary" />
                      <span>Đang đọc địa chỉ...</span>
                    </>
                  ) : (
                    <>
                      <span className="inline-block h-2 w-2 rounded-full bg-emerald-500 animate-pulse" />
                      <span className="hidden sm:inline">Kéo ghim đỏ để chọn vị trí</span>
                      <span className="sm:hidden">Kéo ghim vị trí</span>
                    </>
                  )}
                </div>
              </div>
            </div>

            {/* CỘT FORM NHẬP THÔNG TIN (5 cột trên Desktop) */}
            <div className="lg:col-span-5 p-5 space-y-3.5 overflow-y-auto bg-card">
              {!isCheckout && (
                <div className="grid gap-3 sm:grid-cols-2">
                  <Field label="Họ và tên người nhận" error={errors.recipientName} required>
                    <div className="relative">
                      <Input
                        value={recipientName}
                        onChange={(e) => setRecipientName(e.target.value)}
                        placeholder="Nguyễn Văn A"
                        className="pl-8 text-xs sm:text-sm rounded-xl h-9.5"
                      />
                      <User className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
                    </div>
                  </Field>

                  <Field label="Số điện thoại" error={errors.phone} required>
                    <div className="relative">
                      <Input
                        value={phone}
                        onChange={(e) => setPhone(e.target.value)}
                        placeholder="0912345678"
                        className="pl-8 text-xs sm:text-sm rounded-xl h-9.5"
                      />
                      <Phone className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
                    </div>
                  </Field>
                </div>
              )}
              <div className="grid gap-2.5 grid-cols-3">
                <Field label="Tỉnh / Thành">
                  <Input
                    value={province}
                    onChange={(e) => setProvince(e.target.value)}
                    placeholder="Hồ Chí Minh"
                    className="text-xs h-9 rounded-xl"
                  />
                </Field>

                <Field label="Quận / Huyện">
                  <Input
                    value={district}
                    onChange={(e) => setDistrict(e.target.value)}
                    placeholder="Quận 1"
                    className="text-xs h-9 rounded-xl"
                  />
                </Field>

                <Field label="Phường / Xã">
                  <Input
                    value={ward}
                    onChange={(e) => setWard(e.target.value)}
                    placeholder="Bến Nghé"
                    className="text-xs h-9 rounded-xl"
                  />
                </Field>
              </div>

              <Field label="Địa chỉ chi tiết (Số nhà, toà nhà, đường)" error={errors.detailAddress} required>
                <div className="relative">
                  <Input
                    value={detailAddress}
                    onChange={(e) => setDetailAddress(e.target.value)}
                    placeholder="Ví dụ: 123 Lê Lợi, Chung cư A…"
                    className="pl-8 text-xs sm:text-sm rounded-xl h-9.5"
                  />
                  <Building className="absolute left-2.5 top-2.5 h-4 w-4 text-muted-foreground" />
                </div>
              </Field>

              <Field label="Địa chỉ đầy đủ (giao hàng)">
                <div className="rounded-xl border bg-muted/30 p-2.5 text-xs text-foreground/90 leading-relaxed font-medium">
                  {fullAddress || detailAddress || 'Chưa chọn vị trí trên bản đồ'}
                </div>
              </Field>

              {!isCheckout && (
                <label className="flex items-center gap-2.5 cursor-pointer select-none pt-1">
                  <input
                    type="checkbox"
                    checked={isDefault}
                    onChange={(e) => setIsDefault(e.target.checked)}
                    className="h-4 w-4 rounded border-border text-primary focus:ring-primary/20 accent-primary"
                  />
                  <span className="text-xs sm:text-sm font-medium text-foreground">
                    Đặt làm địa chỉ nhận hàng mặc định
                  </span>
                </label>
              )}
            </div>
          </div>

          {/* Footer Actions */}
          <div className="flex items-center justify-between border-t bg-muted/15 px-5 py-3 shrink-0">
            <div className="flex items-center gap-1.5 text-xs text-muted-foreground font-mono">
              <MapPin className="h-3.5 w-3.5 text-red-500" />
              <span>
                {coords.lat.toFixed(5)}, {coords.lng.toFixed(5)}
              </span>
              {gpsAccuracy != null && (
                <span className="rounded bg-primary/10 px-1.5 py-0.5 text-[11px] font-sans font-semibold text-primary">
                  {formatAccuracy(gpsAccuracy)}
                </span>
              )}
            </div>
            <div className="flex items-center gap-2.5">
              <Button
                type="button"
                variant="outline"
                onClick={onClose}
                disabled={isSubmitting}
                className="rounded-xl h-9.5 px-4 text-xs font-semibold"
              >
                Huỷ
              </Button>
              <Button
                type="submit"
                disabled={isSubmitting}
                className="rounded-xl h-9.5 px-6 text-xs font-semibold shadow-xs"
              >
                {isSubmitting ? (
                  <>
                    <Loader2 className="mr-2 h-4 w-4 animate-spin" />
                    {isCheckout ? 'Đang áp dụng...' : 'Đang lưu...'}
                  </>
                ) : (
                  <>
                    <Check className="mr-1.5 h-4 w-4" />
                    {isCheckout ? 'Áp dụng địa chỉ' : 'Lưu địa chỉ'}
                  </>
                )}
              </Button>
            </div>
          </div>
        </form>
      </div>
    </div>,
    document.body,
  )
}
