import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <section className="space-y-3">
      <h1 className="text-2xl font-bold tracking-tight">Page not found</h1>
      <Link to="/" className="inline-flex min-h-11 items-center text-sm font-semibold text-spruce underline underline-offset-2">
        Back to home
      </Link>
    </section>
  )
}
