import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

/**
 * Helper nối class có điều kiện (shadcn/ui convention).
 * docs: 05-architecture.md §5 (src/lib/utils)
 */
export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}