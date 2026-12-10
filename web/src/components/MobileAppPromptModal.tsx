'use client';

import React, { useEffect, useState } from 'react';
import Link from 'next/link';
import { Download, Smartphone, X } from 'lucide-react';

const DISMISS_KEY = 'mas_billcraft_phone_prompt_dismissed';

function isPhoneViewportOrAgent(): boolean {
  if (typeof window === 'undefined') return false;
  const ua = navigator.userAgent || '';
  const isTablet = /iPad|Tablet/i.test(ua);
  if (isTablet) return false;
  const isMobileUa = /Android.*Mobile|iPhone|iPod|Opera Mini|IEMobile|WPDesktop/i.test(ua);
  const isNarrowPhone = window.innerWidth <= 640;
  return isMobileUa || isNarrowPhone;
}

export function MobileAppPromptModal() {
  const [open, setOpen] = useState(false);

  useEffect(() => {
    try {
      if (window.sessionStorage.getItem(DISMISS_KEY) === '1') return;
    } catch {
      // Ignore storage access errors in private browsing
    }

    if (isPhoneViewportOrAgent()) {
      setOpen(true);
    }
  }, []);

  const dismiss = () => {
    setOpen(false);
    try {
      window.sessionStorage.setItem(DISMISS_KEY, '1');
    } catch {
      // Ignore storage access errors
    }
  };

  if (!open) return null;

  return (
    <div
      className="no-print fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-ink-950/60 backdrop-blur-[2px] p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="mobile-app-prompt-title"
    >
      <div className="w-full max-w-sm rounded-2xl bg-white border border-paper-300 shadow-2xl overflow-hidden">
        <div className="bg-ink-950 text-paper-100 px-5 py-4 flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-ink-800 border border-ink-700 flex items-center justify-center shrink-0">
              <Smartphone className="w-5 h-5 text-paper-100" />
            </div>
            <div>
              <span className="inline-block text-[10px] font-mono uppercase tracking-[0.16em] text-paper-300">
                Android App &bull; v1.1
              </span>
              <h2
                id="mobile-app-prompt-title"
                className="text-base font-semibold text-white leading-snug"
              >
                Download MAS BillCraft GST
              </h2>
            </div>
          </div>
          <button
            type="button"
            onClick={dismiss}
            aria-label="Close download prompt"
            className="p-1.5 rounded-lg text-paper-300 hover:text-white hover:bg-ink-800 transition"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4">
          <p className="text-xs text-ink-700 leading-relaxed">
            Use the native Android app for faster offline GST &amp; Non-GST billing, Google Cloud
            sync, and 1-tap A4 PDF sharing directly from your phone.
          </p>

          <div className="rounded-lg bg-paper-50 border border-paper-300 px-3 py-2 text-[11px] text-ink-600">
            Already have v1.0 installed? Installing v1.1 updates in place with zero data loss.
          </div>

          <div className="flex flex-col gap-2">
            <Link
              href="/download"
              onClick={dismiss}
              className="w-full inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-lg text-sm font-semibold bg-ink-950 hover:bg-ink-800 text-paper-100 transition"
            >
              <Download className="w-4 h-4" />
              Download Android App
            </Link>
            <button
              type="button"
              onClick={dismiss}
              className="w-full px-4 py-2 rounded-lg text-xs font-medium text-ink-600 hover:text-ink-950 hover:bg-paper-100 transition"
            >
              Continue on Web App
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
