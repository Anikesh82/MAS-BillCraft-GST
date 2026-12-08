'use client';

import React from 'react';
import { Check, Download, Laptop, ShieldCheck, Smartphone } from 'lucide-react';

interface DownloadAppViewProps {
  onStartWebBilling: () => void;
}

export function DownloadAppView({ onStartWebBilling }: DownloadAppViewProps) {
  return (
    <div className="max-w-5xl mx-auto space-y-6">
      {/* Matte Charcoal Hero */}
      <div className="bg-ink-950 text-paper-100 rounded-xl p-7 sm:p-9 border border-ink-800">
        <span className="inline-block px-2.5 py-1 rounded text-[10px] font-semibold uppercase tracking-[0.18em] bg-ink-800 text-paper-200">
          Android App &amp; Desktop Web Companion
        </span>
        <h2 className="text-2xl sm:text-3xl font-bold text-white tracking-tight mt-3 max-w-2xl">
          MAS BillCraft GST on Your Android Phone — or Right Here in Your Browser.
        </h2>
        <p className="text-sm text-paper-300 mt-3 max-w-2xl leading-relaxed">
          Install the native Android APK for offline-first mobile billing, Firebase Google Cloud
          sync, and recurring payment reminders, or continue using this zero-install Next.js web
          app on any laptop, tablet, or iPhone.
        </p>

        <div className="flex flex-wrap items-center gap-3 mt-6">
          <a
            href="/downloads/mas-billcraft-gst.apk"
            download="MAS-BillCraft-GST.apk"
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-semibold bg-paper-100 hover:bg-white text-ink-950 transition"
          >
            <Download className="w-4 h-4" />
            Download Android APK
          </a>
          <button
            type="button"
            onClick={onStartWebBilling}
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-medium bg-ink-800 hover:bg-ink-700 text-paper-100 border border-ink-700 transition"
          >
            <Laptop className="w-4 h-4" />
            Use Web App Now
          </button>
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
          How to Install the Android APK on Your Phone
        </h3>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-xs text-ink-600">
          {[
            {
              step: '01',
              title: 'Export or Download APK',
              body: 'Export the signed APK from AI Studio (or download from your hosted /downloads/mas-billcraft-gst.apk link) onto your Android device.',
            },
            {
              step: '02',
              title: 'Allow Browser Installs',
              body: 'Tap the downloaded APK file. If prompted by Android, enable "Install unknown apps" for your browser or Files app.',
            },
            {
              step: '03',
              title: 'Sign In or Use Guest Mode',
              body: 'Open MAS BillCraft GST. Sign in with Google for cloud backup, use your offline User ID, or proceed immediately as a guest.',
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
