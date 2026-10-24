import { motion, type Variants } from 'framer-motion'
import { BookCard } from '@/features/shared/components/BookCard.tsx'
import type { BookListResponse } from '@/types/catalog.ts'
import { cn } from '@/lib/utils.ts'

const containerVariants: Variants = {
  hidden: { opacity: 0 },
  visible: {
    opacity: 1,
    transition: {
      staggerChildren: 0.05,
      delayChildren: 0.02,
    },
  },
}

const itemVariants: Variants = {
  hidden: { opacity: 0, y: 16, scale: 0.98 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: {
      duration: 0.35,
      ease: 'easeOut',
    },
  },
}

export function BookGrid({
  books,
  className,
}: {
  books: BookListResponse[]
  className?: string
}) {
  return (
    <motion.div
      variants={containerVariants}
      initial="hidden"
      animate="visible"
      key={books.map((b) => b.id).join(',')}
      className={cn(
        'grid grid-cols-2 gap-3.5 sm:grid-cols-3 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 sm:gap-4 lg:gap-5 items-stretch',
        className,
      )}
    >
      {books.map((book) => (
        <motion.div key={book.id} variants={itemVariants} className="h-full flex flex-col">
          <BookCard book={book} />
        </motion.div>
      ))}
    </motion.div>
  )
}
