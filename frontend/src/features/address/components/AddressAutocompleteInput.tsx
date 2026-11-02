import { useState, useRef, useEffect } from 'react'
import {
  MapPin,
  Loader2,
  X,
} from 'lucide-react'
import { Input } from '@/features/shared/ui/Input.tsx'
import {
  searchAddressOsm,
  type LocationSuggestion,
} from '@/features/address/services/osmLocation.ts'
import { cn } from '@/lib/utils.ts'

interface AddressAutocompleteInputProps {
  value: string
  onChange: (value: string) => void
  onSelectSuggestion?: (suggestion: LocationSuggestion) => void
  onOpenMap?: () => void
  placeholder?: string
  className?: string
  error?: string
}

export function AddressAutocompleteInput({
  value,
  onChange,
  onSelectSuggestion,
  onOpenMap,
  placeholder = 'Nhập số nhà, tên đường, khu vực (gợi ý tự động)…',
  className,
  error,
}: AddressAutocompleteInputProps) {
  const [suggestions, setSuggestions] = useState<LocationSuggestion[]>([])
  const [isSearching, setIsSearching] = useState(false)
  const [showSuggestions, setShowSuggestions] = useState(false)

  const containerRef = useRef<HTMLDivElement | null>(null)
  const searchTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null)

  // Đóng dropdown khi click ra ngoài
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setShowSuggestions(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    return () => document.removeEventListener('mousedown', handleClickOutside)
  }, [])

  // Xử lý tìm kiếm thời gian thực
  const handleInputChange = (text: string) => {
    onChange(text)
    if (searchTimeoutRef.current) clearTimeout(searchTimeoutRef.current)

    if (text.trim().length < 2) {
      setSuggestions([])
      setShowSuggestions(false)
      setIsSearching(false)
      return
    }

    setIsSearching(true)
    searchTimeoutRef.current = setTimeout(async () => {
      try {
        const list = await searchAddressOsm(text)
        setSuggestions(list)
        setShowSuggestions(list.length > 0)
      } catch {
        setSuggestions([])
      } finally {
        setIsSearching(false)
      }
    }, 350)
  }

  // Chọn một gợi ý địa chỉ thực tế từ bản đồ
  const handleSelect = (item: LocationSuggestion) => {
    onChange(item.displayName)
    setShowSuggestions(false)
    setSuggestions([])
    onSelectSuggestion?.(item)
  }

  return (
    <div ref={containerRef} className={cn('relative space-y-1', className)}>
      {/* Input Field with embedded map button */}
      <div className="relative flex items-center">
        <Input
          value={value}
          onChange={(e) => handleInputChange(e.target.value)}
          onFocus={() => {
            if (suggestions.length > 0) setShowSuggestions(true)
          }}
          placeholder={placeholder}
          className="pl-9 pr-28 h-10 rounded-xl text-xs sm:text-sm font-medium"
        />
        <MapPin className="absolute left-3 top-3 h-4 w-4 text-red-500 pointer-events-none" />

        {/* Action icons on right */}
        <div className="absolute right-1.5 top-1.5 flex items-center gap-1.5">
          {isSearching && (
            <Loader2 className="h-4 w-4 animate-spin text-primary pointer-events-none mr-1" />
          )}

          {value && !isSearching && (
            <button
              type="button"
              onClick={() => {
                onChange('')
                setSuggestions([])
                setShowSuggestions(false)
              }}
              className="p-1 text-muted-foreground hover:text-foreground rounded-lg transition-colors"
              aria-label="Xoá địa chỉ"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}

          {onOpenMap && (
            <button
              type="button"
              onClick={onOpenMap}
              className="flex items-center gap-1 text-[11px] font-semibold text-primary bg-primary/10 hover:bg-primary/20 px-2.5 py-1 rounded-lg transition-colors border border-primary/20 shadow-2xs"
              title="Mở bản đồ kéo thả ghim vị trí"
            >
              <MapPin className="h-3 w-3 text-red-500" />
              <span>Bản đồ</span>
            </button>
          )}
        </div>
      </div>

      {error && <p className="text-xs text-destructive">{error}</p>}

      {/* Dropdown Suggestions List */}
      {showSuggestions && suggestions.length > 0 && (
        <div className="absolute top-full left-0 right-0 mt-1 max-h-60 overflow-y-auto rounded-xl border border-border/80 bg-background/98 backdrop-blur-md p-1.5 shadow-2xl z-50 divide-y divide-border/40 animate-in fade-in zoom-in-95 duration-150">
          <div className="px-2.5 py-1 text-[10px] font-semibold text-muted-foreground uppercase tracking-wider">
            Gợi ý địa chỉ thực tế từ OpenStreetMap:
          </div>
          {suggestions.map((item, idx) => (
            <button
              key={idx}
              type="button"
              onClick={() => handleSelect(item)}
              className="w-full text-left px-3 py-2 text-xs sm:text-sm hover:bg-accent rounded-lg flex items-start gap-2.5 transition-colors group"
            >
              <div className="flex h-5 w-5 shrink-0 items-center justify-center rounded-md bg-red-500/10 text-red-500 group-hover:bg-red-500 group-hover:text-white transition-colors mt-0.5">
                <MapPin className="h-3 w-3" />
              </div>
              <div className="min-w-0 flex-1">
                <p className="font-bold text-foreground line-clamp-1">
                  {item.road || item.displayName.split(',')[0]}
                </p>
                <p className="text-[11px] text-muted-foreground line-clamp-1 mt-0.5">
                  {item.displayName}
                </p>
              </div>
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
