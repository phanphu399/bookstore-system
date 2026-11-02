import { cn } from '@/lib/utils.ts';
import { buttonVariants } from '@/features/shared/ui/button-variants.ts';
import { Spinner } from '@/features/shared/ui/Spinner.tsx';
import type { VariantProps } from 'class-variance-authority';
import type { ButtonHTMLAttributes } from 'react';

/**
 * Button dành riêng cho khu vực admin.
 * Đảm bảo style, size và trạng thái loading thống nhất trong toàn bộ admin UI.
 */
export type AdminButtonProps = ButtonHTMLAttributes<HTMLButtonElement> &
  VariantProps<typeof buttonVariants> & {
    loading?: boolean;
  };

export function AdminButton({
  className,
  variant,
  size,
  type = 'button',
  loading = false,
  disabled,
  children,
  ...props
}: AdminButtonProps) {
  return (
    <button
      type={type}
      className={cn(buttonVariants({ variant, size }), className)}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      {...props}
    >
      {loading && <Spinner className="h-4 w-4 mr-1" />}
      {children}
    </button>
  );
}
