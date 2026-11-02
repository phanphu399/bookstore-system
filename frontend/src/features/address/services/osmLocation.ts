export interface LocationSuggestion {
  displayName: string
  lat: number
  lon: number
  province: string
  district: string
  ward: string
  road: string
  houseNumber: string
}

interface NominatimResult {
  place_id: number
  lat: string
  lon: string
  display_name: string
  name?: string
  address?: {
    house_number?: string
    road?: string
    pedestrian?: string
    street?: string
    suburb?: string
    quarter?: string
    neighbourhood?: string
    ward?: string
    village?: string
    city_district?: string
    district?: string
    county?: string
    town?: string
    city?: string
    state?: string
    province?: string
    country?: string
  }
}

/** Chuẩn hoá tên địa danh Việt Nam từ dữ liệu OSM */
function extractOsmDetails(item: NominatimResult): LocationSuggestion {
  const addr = (item.address || {}) as Record<string, string | undefined>
  const lat = parseFloat(item.lat)
  const lon = parseFloat(item.lon)

  const houseNumber = addr.house_number || ''
  const road = addr.road || addr.pedestrian || addr.street || ''
  const ward = addr.suburb || addr.quarter || addr.ward || addr.neighbourhood || addr.village || ''
  const district = addr.city_district || addr.district || addr.county || addr.town || ''
  const province = addr.city || addr.state || addr.province || ''
  const amenity = addr.amenity || addr.building || addr.shop || addr.office || addr.tourism || ''

  const landmark = amenity || (item.name && item.name !== road && item.name !== ward && item.name !== district && item.name !== province ? item.name : '')
  const streetWithNumber = houseNumber && road ? `${houseNumber} ${road}` : road || houseNumber
  const specificRoad = [landmark, streetWithNumber].filter(Boolean).join(', ') || landmark || streetWithNumber || ''

  // Xây dựng địa chỉ ngắn gọn, loại bỏ mã bưu chính và tên nước dư thừa
  const parts = [
    specificRoad,
    ward,
    district,
    province,
  ].filter(Boolean)

  const cleanName = parts.length > 0
    ? parts.join(', ')
    : (item.display_name || '').replace(/,\s*\d{5,6}/g, '').replace(/,\s*Việt Nam$/i, '')

  return {
    displayName: cleanName,
    lat,
    lon,
    province,
    district,
    ward,
    road: specificRoad,
    houseNumber,
  }
}

/** Tìm kiếm gợi ý địa chỉ theo thời gian thực (real-time autocomplete) */
export async function searchAddressOsm(query: string, signal?: AbortSignal): Promise<LocationSuggestion[]> {
  const trimmed = query.trim()
  if (!trimmed || trimmed.length < 2) return []

  try {
    const url = `https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&countrycodes=vn&limit=6&q=${encodeURIComponent(
      trimmed,
    )}`

    const res = await fetch(url, {
      signal,
      headers: {
        'Accept-Language': 'vi,en',
      },
    })

    if (!res.ok) throw new Error('Nominatim error')
    const list: NominatimResult[] = await res.json()
    if (list && list.length > 0) {
      return list.map(extractOsmDetails)
    }
  } catch (err: unknown) {
    if ((err as Error)?.name === 'AbortError') throw err
    // Nếu Nominatim lỗi mạng, fallback sang Photon API (Komoot OpenStreetMap)
  }

  // Fallback: Photon Komoot API
  try {
    const photonUrl = `https://photon.komoot.io/api/?q=${encodeURIComponent(
      trimmed,
    )}&limit=6&lat=14.0583&lon=108.2772`
    const res = await fetch(photonUrl, { signal })
    if (!res.ok) return []
    const data = await res.json()
    interface PhotonFeature {
      properties?: Record<string, string>
      geometry?: { coordinates?: [number, number] }
    }
    const features: PhotonFeature[] = data?.features || []

    return features.map((f: PhotonFeature) => {
      const p = f.properties || {}
      const [lon, lat] = f.geometry?.coordinates || [105.85, 21.02]
      const houseNumber = p.housenumber || ''
      const street = p.street || ''
      const road = houseNumber && street ? `${houseNumber} ${street}` : street || p.name || ''
      const district = p.district || ''
      const province = p.city || p.state || ''

      const parts = [road, district, province].filter(Boolean)
      const cleanName = parts.length > 0 ? parts.join(', ') : p.name || 'Địa chỉ không tên'

      return {
        displayName: cleanName,
        lat,
        lon,
        province,
        district,
        ward: '',
        road,
        houseNumber,
      }
    })
  } catch {
    return []
  }
}

/** Đảo toạ độ GPS ra tên địa chỉ (Reverse Geocoding) khi kéo thả ghim trên bản đồ */
export async function reverseGeocodeOsm(
  lat: number,
  lon: number,
  signal?: AbortSignal,
): Promise<LocationSuggestion | null> {
  try {
    const url = `https://nominatim.openstreetmap.org/reverse?format=json&addressdetails=1&lat=${lat}&lon=${lon}`
    const res = await fetch(url, {
      signal,
      headers: {
        'Accept-Language': 'vi,en',
      },
    })
    if (!res.ok) return null
    const data: NominatimResult = await res.json()
    if (!data || !data.address) return null
    return extractOsmDetails(data)
  } catch {
    return null
  }
}
