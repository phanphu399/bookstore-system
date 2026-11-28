const CLOUDINARY_UPLOAD_SEGMENT = '/image/upload/'

/**
 * Tự động chèn tham số tối ưu Cloudinary (`f_auto,q_auto` + `c_limit,w_<width>`)
 * cho URL từ `res.cloudinary.com`, giúp trình duyệt nhận WebP/AVIF đúng kích thước khung.
 * URL ngoài (picsum, unsplash, v.v.) hoặc URL đã có transform được giữ nguyên.
 */
export function optimizeCloudinaryUrl(
  src?: string | null,
  width?: number,
): string | null | undefined {
  if (!src || !src.includes('res.cloudinary.com') || !src.includes(CLOUDINARY_UPLOAD_SEGMENT)) {
    return src
  }
  const idx = src.indexOf(CLOUDINARY_UPLOAD_SEGMENT)
  const prefix = src.slice(0, idx + CLOUDINARY_UPLOAD_SEGMENT.length)
  const rest = src.slice(idx + CLOUDINARY_UPLOAD_SEGMENT.length)

  const firstSlash = rest.indexOf('/')
  const firstSegment = firstSlash >= 0 ? rest.slice(0, firstSlash) : rest
  const looksLikeTransform =
    firstSegment.includes(',') ||
    /^(f_|q_|w_|h_|c_)/.test(firstSegment)
  if (looksLikeTransform) {
    return src
  }

  const transforms = width && width > 0 ? `f_auto,q_auto,c_limit,w_${Math.round(width)}` : 'f_auto,q_auto'
  return `${prefix}${transforms}/${rest}`
}
