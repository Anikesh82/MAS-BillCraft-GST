import type { Metadata } from 'next';
import Link from 'next/link';
import { ArrowLeft } from 'lucide-react';
import { DownloadAppView } from '@/components/DownloadAppView';

export const metadata: Metadata = {
  title: 'Download MAS BillCraft GST for Android (v1.2)',
  description:
    'Official Android APK download page for MAS BillCraft GST v1.2 — GST & Non-GST quotations, offline billing, A4 PDF templates, and opt-in Cloud Backup.',
};

export default function DownloadPage() {
  return (
    <div className="min-h-screen flex flex-col bg-paper-100 text-ink-950">
      <header className="sticky top-0 z-30 bg-white border-b border-paper-300">
        <div className="max-w-5xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-3">
          <Link href="/" className="flex items-center gap-3 min-w-0">
            <div className="w-9 h-9 rounded-lg bg-ink-950 text-paper-100 flex items-center justify-center font-mono font-bold text-xs shrink-0">
              MAS
            </div>
            <div className="min-w-0">
              <div className="text-sm sm:text-base font-semibold text-ink-950 truncate">
                MAS BillCraft GST
              </div>
              <p className="text-[11px] text-ink-500 truncate">
                Official Android App Download &bull; v1.2
              </p>
            </div>
          </Link>

          <Link
            href="/"
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg text-xs font-medium bg-paper-100 hover:bg-paper-200 text-ink-900 border border-paper-300 transition whitespace-nowrap"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            Web Billing App
          </Link>
        </div>
      </header>

      <main className="flex-1 w-full px-4 sm:px-6 py-7">
        <DownloadAppView />
      </main>
    </div>
  );
}
