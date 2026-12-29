'use client';

import React, { useState } from 'react';
import Link from 'next/link';
import { Check, Copy, Download, Laptop, ShieldCheck, Smartphone } from 'lucide-react';

interface DownloadAppViewProps {
  onStartWebBilling?: () => void;
}

export function DownloadAppView({ onStartWebBilling }: DownloadAppViewProps) {
  const [copiedLink, setCopiedLink] = useState(false);

  const handleCopyDownloadLink = async () => {
    if (typeof window === 'undefined') return;
    const shareUrl = `${window.location.origin}/download`;
    try {
      await navigator.clipboard.writeText(shareUrl);
      setCopiedLink(true);
      window.setTimeout(() => setCopiedLink(false), 2500);
    } catch {
      // Fallback ignored if clipboard is unavailable
    }
  };

  return (
    <div className="max-w-5xl mx-auto space-y-6">
      {/* Matte Charcoal Hero */}
      <div className="bg-ink-950 text-paper-100 rounded-xl p-7 sm:p-9 border border-ink-800">
        <span className="inline-block px-2.5 py-1 rounded text-[10px] font-semibold uppercase tracking-[0.18em] bg-ink-800 text-paper-200">
          Version 1.2 &bull; Official Android Download Page
        </span>
        <h2 className="text-2xl sm:text-3xl font-bold text-white tracking-tight mt-3 max-w-2xl">
          Download MAS BillCraft GST v1.2 for Your Android Phone.
        </h2>
        <p className="text-sm text-paper-300 mt-3 max-w-2xl leading-relaxed">
          Install the native Android APK for offline-first mobile billing, dedicated GST &amp; Non-GST
          quotations, opt-in Cloud Backup, and built-in online update checks—or use our
          zero-install web app on any laptop, tablet, or iPhone.
        </p>

        <div className="flex flex-wrap items-center gap-3 mt-6">
          <a
            href="/downloads/mas-billcraft-gst.apk"
            download="MAS-BillCraft-GST-v1.2.apk"
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-semibold bg-paper-100 hover:bg-white text-ink-950 transition"
          >
            <Download className="w-4 h-4" />
            Download Android APK (v1.2)
          </a>
          <button
            type="button"
            onClick={handleCopyDownloadLink}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg text-sm font-medium bg-ink-800 hover:bg-ink-700 text-paper-100 border border-ink-700 transition"
          >
            {copiedLink ? <Check className="w-4 h-4" /> : <Copy className="w-4 h-4" />}
            {copiedLink ? 'Download Link Copied' : 'Copy Shareable Link'}
          </button>
          {onStartWebBilling ? (
            <button
              type="button"
              onClick={onStartWebBilling}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg text-sm font-medium text-paper-200 hover:text-white transition"
            >
              <Laptop className="w-4 h-4" />
              Use Web App Now
            </button>
          ) : (
            <Link
              href="/"
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg text-sm font-medium text-paper-200 hover:text-white transition"
            >
              <Laptop className="w-4 h-4" />
              Use Web App Now
            </Link>
          )}
        </div>
      </div>

      {/* What's New in v1.2 & Zero Data Loss Upgrade Notice */}
      <div className="bg-white rounded-xl border border-paper-300 p-6 grid grid-cols-1 md:grid-cols-2 gap-6">
        <div className="space-y-2.5">
          <span className="inline-block px-2 py-0.5 rounded text-[10px] font-mono font-semibold uppercase tracking-wider bg-paper-200 text-umber-700">
            What&apos;s New in v1.2
          </span>
          <ul className="space-y-1.5 text-xs text-ink-700 leading-relaxed">
            <li className="flex items-start gap-2">
              <Check className="w-3.5 h-3.5 text-umber-700 mt-0.5 shrink-0" />
              <span><strong>Dedicated Quotations Tab:</strong> Create GST Quotations &amp; Non-GST Estimates separated cleanly from Invoices and Dashboard totals.</span>
            </li>
            <li className="flex items-start gap-2">
              <Check className="w-3.5 h-3.5 text-umber-700 mt-0.5 shrink-0" />
              <span><strong>Separate Quotation Numbering:</strong> Editable <span className="font-mono">QTN-YEAR-0001</span> series independent of GST &amp; Non-GST invoice sequences.</span>
            </li>
            <li className="flex items-start gap-2">
              <Check className="w-3.5 h-3.5 text-umber-700 mt-0.5 shrink-0" />
              <span><strong>Share, Save &amp; Convert to Invoice:</strong> Share or save A4 Quotation PDFs (with Open PDF banner) and convert quotes into fresh invoices in one tap.</span>
            </li>
            <li className="flex items-start gap-2">
              <Check className="w-3.5 h-3.5 text-umber-700 mt-0.5 shrink-0" />
              <span><strong>Opt-In Cloud Backup &amp; Recovery:</strong> Server backup stays OFF by default until enabled; includes on-device recovery and JSON backup v2.</span>
            </li>
          </ul>
        </div>
        <div className="bg-paper-50 border border-paper-300 rounded-lg p-4 flex flex-col justify-between gap-3">
          <div className="space-y-1.5">
            <h3 className="text-sm font-semibold text-ink-950">
              Upgrading from v1.1? Do Not Uninstall.
            </h3>
            <p className="text-xs text-ink-600 leading-relaxed">
              Simply download the v1.2 APK and tap <strong>Update</strong> when Android prompts you.
              Because v1.2 uses the exact same app ID and signing key with a higher build number,
              Android upgrades in place and keeps all your local accounts, Guest Mode bills, and
              cloud-synced records intact.
            </p>
          </div>
          <p className="text-[11px] font-mono text-ink-500">
            Manifest endpoint: /downloads/version.json &bull; Build 3 (v1.2)
          </p>
        </div>
      </div>

      {/* Feature Parity Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="bg-white rounded-xl border border-paper-300 p-5 space-y-2">
          <Smartphone className="w-5 h-5 text-ink-900" />
          <h3 className="text-sm font-semibold text-ink-950">Native Android Experience</h3>
          <p className="text-xs text-ink-600 leading-relaxed">
            Built with Jetpack Compose and Material 3 in a calm Matte Charcoal &amp; Warm Paper
            theme, supporting Google Cloud Sync, local User ID login, and instant Guest Mode.
          </p>
        </div>

        <div className="bg-white rounded-xl border border-paper-300 p-5 space-y-2">
          <ShieldCheck className="w-5 h-5 text-ink-900" />
          <h3 className="text-sm font-semibold text-ink-950">Identical A4 PDF Templates</h3>
          <p className="text-xs text-ink-600 leading-relaxed">
            Both Android and Web default to the exact Classic Bordered GST layout while letting you
            switch to Modern Clean Ledger or Minimal Executive anytime.
          </p>
        </div>

        <div className="bg-white rounded-xl border border-paper-300 p-5 space-y-2">
          <Laptop className="w-5 h-5 text-ink-900" />
          <h3 className="text-sm font-semibold text-ink-950">Private Browser Storage</h3>
          <p className="text-xs text-ink-600 leading-relaxed">
            No account needed on the web app. Your business profile, clients, and issued bills stay
            in browser storage with 1-click JSON backup and CSV export.
          </p>
        </div>
      </div>

      {/* Android APK Sideload Instructions */}
      <div className="bg-white rounded-xl border border-paper-300 p-6">
        <h3 className="text-sm font-semibold text-ink-950 mb-4">
          How to Install or Upgrade the Android APK on Your Phone
        </h3>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs text-ink-600">
          {[
            {
              step: '01',
              title: 'Download APK (v1.2)',
              body: 'Tap Download Android APK above on your phone to save the latest signed v1.2 package.',
            },
            {
              step: '02',
              title: 'Install or Update In Place',
              body: 'Tap the downloaded file. If upgrading from v1.1, Android updates right over the old app with zero data loss.',
            },
            {
              step: '03',
              title: 'Enable Auto Update Alerts',
              body: 'In Android Settings → App Version & Updates, paste your website URL once to get future New Version popups automatically.',
            },
          ].map((item) => (
            <div key={item.step} className="bg-paper-50 border border-paper-300 rounded-lg p-4">
              <div className="inline-flex items-center gap-1.5 font-mono text-[11px] font-bold text-umber-700 mb-1.5">
                <Check className="w-3.5 h-3.5" />
                STEP {item.step}
              </div>
              <div className="font-semibold text-ink-950 text-sm mb-1">{item.title}</div>
              <p className="leading-relaxed">{item.body}</p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
