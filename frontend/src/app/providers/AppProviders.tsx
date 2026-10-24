import { useMemo, type ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AuthProvider } from '@/app/context/AuthProvider.tsx'
import { ToastProvider } from '@/app/providers/ToastProvider.tsx'
import { ErrorBoundary } from '@/app/components/ErrorBoundary.tsx'
import { PwaInstallPrompt } from '@/app/components/PwaInstallPrompt.tsx'
import { ThemeProvider } from '@/app/context/ThemeProvider.tsx'

/**
 * Providers toàn cục (docs 05 §5: src/app): TanStack Query + Toast + Auth.
 */
export function AppProviders({ children }: { children: ReactNode }) {
  const queryClient = useMemo(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            staleTime: 30_000,
            retry: 1,
            refetchOnWindowFocus: false,
          },
        },
      }),
    [],
  )

  return (
    <QueryClientProvider client={queryClient}>
      <ErrorBoundary>
        <ToastProvider>
          <ThemeProvider>
            <AuthProvider>{children}</AuthProvider>
            <PwaInstallPrompt />
          </ThemeProvider>
        </ToastProvider>
      </ErrorBoundary>
    </QueryClientProvider>
  )
}
