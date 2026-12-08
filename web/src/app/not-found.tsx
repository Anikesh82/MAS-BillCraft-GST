import Link from 'next/link';

export default function NotFound() {
  return (
    <div className="min-h-screen flex items-center justify-center bg-paper-100 p-6">
      <div className="max-w-md w-full bg-white border border-paper-300 rounded-xl p-6 text-center space-y-3">
        <div className="text-xs font-mono uppercase tracking-widest text-ink-500">404</div>
        <h1 className="text-lg font-semibold text-ink-950">Page Not Found</h1>
        <p className="text-xs text-ink-600">
          Return to the MAS BillCraft GST workspace to create invoices or download the Android app.
        </p>
        <Link
          href="/"
          className="inline-flex items-center justify-center px-4 py-2 rounded-lg text-xs font-semibold bg-ink-900 text-white hover:bg-ink-800 transition"
        >
          Back to BillCraft Workspace
        </Link>
      </div>
    </div>
  );
}
