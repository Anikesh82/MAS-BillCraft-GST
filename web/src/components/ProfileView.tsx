'use client';

import React, { useRef, useState } from 'react';
import {
  BusinessProfile,
  DEFAULT_TERMS,
  InvoiceTemplateId,
  SUPPORTED_CURRENCIES,
  TEMPLATE_OPTIONS,
  WebAppState,
} from '@/lib/types';
import { buildInvoiceNumber, buildNonGstNumber } from '@/lib/billingMath';
import { createSampleProfile, downloadJsonBackup } from '@/lib/storage';
import { Download, Save, Sparkles, Upload } from 'lucide-react';

interface ProfileViewProps {
  profile: BusinessProfile;
  fullState: WebAppState;
  onSaveProfile: (next: BusinessProfile) => void;
  onImportState: (next: WebAppState) => void;
}

export function ProfileView({
  profile,
  fullState,
  onSaveProfile,
  onImportState,
}: ProfileViewProps) {
  const [form, setForm] = useState<BusinessProfile>({ ...profile });
  const [termsText, setTermsText] = useState(profile.terms.join('\n'));
  const importInputRef = useRef<HTMLInputElement | null>(null);

  const handleFileDataUrl = (
    file: File | undefined,
    field: 'watermarkDataUrl' | 'signatureDataUrl'
  ) => {
    if (!file) return;
    if (file.size > 2 * 1024 * 1024) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        setForm((prev) => ({ ...prev, [field]: reader.result as string }));
      }
    };
    reader.readAsDataURL(file);
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedTerms = termsText
      .split('\n')
      .map((line) => line.trim())
      .filter(Boolean);
    onSaveProfile({
      ...form,
      setupComplete: true,
      terms: cleanedTerms.length > 0 ? cleanedTerms : [...DEFAULT_TERMS],
    });
  };

  const handleLoadSample = () => {
    const sample = createSampleProfile();
    setForm(sample);
    setTermsText(sample.terms.join('\n'));
  };

  const handleImportJson = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result)) as WebAppState;
        if (parsed && parsed.profile) {
          onImportState(parsed);
          setForm({ ...parsed.profile });
          setTermsText((parsed.profile.terms || DEFAULT_TERMS).join('\n'));
        }
      } catch {
        // Invalid JSON ignored gracefully
      }
    };
    reader.readAsText(file);
    e.target.value = '';
  };

  const previewNextNo = buildInvoiceNumber(form);
  const previewNonGstNo = buildNonGstNumber(form);

  return (
    <div className="max-w-4xl mx-auto space-y-5">
      <div className="bg-white rounded-xl border border-paper-300 overflow-hidden">
        <div className="bg-ink-950 text-paper-100 px-6 py-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <span className="inline-block px-2.5 py-0.5 rounded text-[10px] font-semibold uppercase tracking-widest bg-ink-800 text-paper-200 mb-1.5">
              {profile.setupComplete ? 'Business Profile' : 'One-Time Setup'}
            </span>
            <h2 className="text-lg font-semibold text-white">Company Profile &amp; Bill Defaults</h2>
            <p className="text-xs text-paper-300 mt-1">
              Stored locally in your browser. Zero external servers or cloud fees.
            </p>
          </div>
          <button
            type="button"
            onClick={handleLoadSample}
            className="self-start sm:self-center inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium bg-ink-800 hover:bg-ink-700 text-paper-100 border border-ink-700 transition"
          >
            <Sparkles className="w-3.5 h-3.5" />
            Load Sample Layout
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-6">
          {/* Company Identity */}
          <div className="space-y-3">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-500">
              Company Identity (Invoice Header)
            </h3>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3.5">
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Company / Business Name *
                </label>
                <input
                  type="text"
                  required
                  value={form.companyName}
                  onChange={(e) => setForm({ ...form, companyName: e.target.value })}
                  placeholder="YOUR COMPANY NAME"
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Company GSTIN
                </label>
                <input
                  type="text"
                  value={form.gstNo}
                  onChange={(e) => setForm({ ...form, gstNo: e.target.value.toUpperCase() })}
                  placeholder="07AAAAA0000A1Z5"
                  className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300"
                />
              </div>
              <div className="md:col-span-2">
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Registered Address
                </label>
                <input
                  type="text"
                  value={form.address}
                  onChange={(e) => setForm({ ...form, address: e.target.value })}
                  placeholder="Street, City, State - Postal Code"
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">Header Email</label>
                <input
                  type="email"
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">Header Phone</label>
                <input
                  type="text"
                  value={form.phone}
                  onChange={(e) => setForm({ ...form, phone: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300"
                />
              </div>
            </div>
          </div>

          {/* Numbering & Defaults */}
          <div className="pt-4 border-t border-paper-200 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-500">
                Independent Numbering Series &amp; Default Currency
              </h3>
              <div className="flex flex-wrap items-center gap-1.5">
                <span className="font-mono text-[11px] px-2.5 py-1 rounded bg-paper-100 border border-paper-300 text-ink-900">
                  GST: {previewNextNo}
                </span>
                <span className="font-mono text-[11px] px-2.5 py-1 rounded bg-paper-100 border border-paper-300 text-ink-700">
                  Non-GST: {previewNonGstNo}
                </span>
              </div>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">GST Prefix</label>
                <input
                  type="text"
                  value={form.invPrefix}
                  onChange={(e) => setForm({ ...form, invPrefix: e.target.value.toUpperCase() })}
                  className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">GST Year</label>
                <input
                  type="text"
                  value={form.invYear}
                  onChange={(e) => setForm({ ...form, invYear: e.target.value })}
                  className="w-full px-3 py-2 text-sm font-mono rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">Next GST #</label>
                <input
                  type="number"
                  min={1}
                  value={form.nextSeq}
                  onChange={(e) =>
                    setForm({ ...form, nextSeq: Math.max(1, parseInt(e.target.value, 10) || 1) })
                  }
                  className="w-full px-3 py-2 text-sm font-mono rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">Currency</label>
                <select
                  value={form.defaultCurrency}
                  onChange={(e) => setForm({ ...form, defaultCurrency: e.target.value })}
                  className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300 bg-white"
                >
                  {SUPPORTED_CURRENCIES.map((c) => (
                    <option key={c.code} value={c.code}>
                      {c.code} ({c.symbol.trim()})
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1">
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Non-GST Prefix
                </label>
                <input
                  type="text"
                  value={form.nonGstPrefix || 'BILL'}
                  onChange={(e) =>
                    setForm({ ...form, nonGstPrefix: e.target.value.toUpperCase() })
                  }
                  placeholder="BILL"
                  className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-ink-700 mb-1">
                  Next Non-GST #
                </label>
                <input
                  type="number"
                  min={1}
                  value={form.nextNonGstSeq || 1}
                  onChange={(e) =>
                    setForm({
                      ...form,
                      nextNonGstSeq: Math.max(1, parseInt(e.target.value, 10) || 1),
                    })
                  }
                  className="w-full px-3 py-2 text-sm font-mono rounded-lg border border-paper-300"
                />
              </div>
              <div className="col-span-2 flex items-end">
                <p className="text-[11px] text-ink-500 leading-snug pb-1.5">
                  Non-GST bills use their own independent sequence so regular GST invoice numbering is never affected.
                </p>
              </div>
            </div>
          </div>

          {/* Default Bill Template */}
          <div className="pt-4 border-t border-paper-200 space-y-2.5">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-500">
              Default Invoice PDF Template
            </h3>
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
              {TEMPLATE_OPTIONS.map((tpl) => {
                const selected = form.defaultTemplate === tpl.id;
                return (
                  <button
                    key={tpl.id}
                    type="button"
                    onClick={() =>
                      setForm({ ...form, defaultTemplate: tpl.id as InvoiceTemplateId })
                    }
                    className={`p-3 rounded-lg border text-left transition ${
                      selected
                        ? 'bg-ink-900 text-white border-ink-900'
                        : 'bg-paper-50 text-ink-900 border-paper-300 hover:bg-paper-100'
                    }`}
                  >
                    <div className="text-xs font-semibold">{tpl.label}</div>
                    <div
                      className={`text-[11px] mt-1 leading-snug ${
                        selected ? 'text-paper-300' : 'text-ink-500'
                      }`}
                    >
                      {tpl.description}
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Watermark & Signature */}
          <div className="pt-4 border-t border-paper-200 grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="bg-paper-50 border border-paper-300 rounded-lg p-3.5 space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-ink-800">Watermark Logo (Optional)</span>
                {form.watermarkDataUrl && (
                  <button
                    type="button"
                    onClick={() => setForm({ ...form, watermarkDataUrl: '' })}
                    className="text-[11px] text-red-700 hover:underline"
                  >
                    Remove
                  </button>
                )}
              </div>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp"
                onChange={(e) => handleFileDataUrl(e.target.files?.[0], 'watermarkDataUrl')}
                className="block w-full text-xs text-ink-600"
              />
            </div>

            <div className="bg-paper-50 border border-paper-300 rounded-lg p-3.5 space-y-2">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold text-ink-800">
                  Authorised Signature Image (Optional)
                </span>
                {form.signatureDataUrl && (
                  <button
                    type="button"
                    onClick={() => setForm({ ...form, signatureDataUrl: '' })}
                    className="text-[11px] text-red-700 hover:underline"
                  >
                    Remove
                  </button>
                )}
              </div>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp"
                onChange={(e) => handleFileDataUrl(e.target.files?.[0], 'signatureDataUrl')}
                className="block w-full text-xs text-ink-600"
              />
            </div>
          </div>

          {/* Terms & Conditions */}
          <div className="pt-4 border-t border-paper-200">
            <label className="block text-xs font-semibold uppercase tracking-wider text-ink-500 mb-1.5">
              Terms &amp; Conditions (one line per clause)
            </label>
            <textarea
              rows={5}
              value={termsText}
              onChange={(e) => setTermsText(e.target.value)}
              className="w-full px-3 py-2 text-xs leading-relaxed rounded-lg border border-paper-300"
            />
          </div>

          {/* Submit & Local Backup */}
          <div className="pt-4 border-t border-paper-200 flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => downloadJsonBackup(fullState)}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-paper-300 text-ink-800 hover:bg-paper-100"
              >
                <Download className="w-3.5 h-3.5" />
                Export JSON Backup
              </button>
              <button
                type="button"
                onClick={() => importInputRef.current?.click()}
                className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-medium border border-paper-300 text-ink-800 hover:bg-paper-100"
              >
                <Upload className="w-3.5 h-3.5" />
                Restore Backup
              </button>
              <input
                ref={importInputRef}
                type="file"
                accept="application/json"
                onChange={handleImportJson}
                className="hidden"
              />
            </div>

            <button
              type="submit"
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg text-sm font-semibold bg-ink-900 hover:bg-ink-800 text-white transition"
            >
              <Save className="w-4 h-4" />
              Save Profile &amp; Go to Billing
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
