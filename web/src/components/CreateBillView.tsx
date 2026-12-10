'use client';

import React, { useState } from 'react';
import {
  BUILTIN_TAX_PRESETS,
  BusinessProfile,
  ClientRef,
  DraftBill,
  InvoiceTemplateId,
  SUPPORTED_CURRENCIES,
  TEMPLATE_OPTIONS,
} from '@/lib/types';
import {
  buildBillNumber,
  calculateBillTotals,
  formatMoney,
  formatRate,
  validateGstin,
  validatePan,
} from '@/lib/billingMath';
import { InvoicePreview } from './InvoicePreview';
import {
  FileCheck2,
  Lock,
  Plus,
  Printer,
  RotateCcw,
  Trash2,
  Unlock,
  UserPlus,
} from 'lucide-react';

interface CreateBillViewProps {
  profile: BusinessProfile;
  draft: DraftBill;
  clients: ClientRef[];
  onChangeDraft: (updater: (prev: DraftBill) => DraftBill) => void;
  onSaveClientFromDraft: () => void;
  onResetDraft: () => void;
  onIssueAndPrint: () => void;
  onPrintOnly: () => void;
}

export function CreateBillView({
  profile,
  draft,
  clients,
  onChangeDraft,
  onSaveClientFromDraft,
  onResetDraft,
  onIssueAndPrint,
  onPrintOnly,
}: CreateBillViewProps) {
  const [unlockBillNo, setUnlockBillNo] = useState(false);
  const totals = calculateBillTotals(draft);
  const gstinErr = draft.isNonGst ? null : validateGstin(draft.ref.gstNo);
  const panErr = validatePan(draft.ref.pan);

  const handleToggleBillMode = (nextIsNonGst: boolean) => {
    if (draft.isNonGst === nextIsNonGst) return;
    onChangeDraft((prev) => ({
      ...prev,
      isNonGst: nextIsNonGst,
      invoiceNo:
        !prev.viewingHistoryId && !unlockBillNo
          ? buildBillNumber(profile, nextIsNonGst)
          : prev.invoiceNo,
    }));
  };

  const handleSelectClient = (clientId: string) => {
    const found = clients.find((c) => c.id === clientId);
    if (!found) return;
    onChangeDraft((prev) => ({
      ...prev,
      ref: {
        id: found.id,
        accountName: found.accountName,
        registeredAddress: found.registeredAddress,
        pan: found.pan,
        gstNo: found.gstNo,
        shippingAddress: found.shippingAddress,
        phone: found.phone,
        email: found.email,
      },
    }));
  };

  const handlePresetChange = (presetId: string) => {
    const preset = BUILTIN_TAX_PRESETS.find((p) => p.id === presetId);
    if (!preset) return;
    onChangeDraft((prev) => ({
      ...prev,
      currencyCode: preset.currencyCode,
      tax1Label: preset.tax1Label,
      tax1Rate: preset.tax1Rate,
      tax2Label: preset.tax2Label,
      tax2Rate: preset.tax2Rate,
      useDualTax: preset.useDualTax,
    }));
  };

  const handleItemChange = (
    itemId: string,
    field: 'description' | 'qty' | 'unitPrice' | 'amount',
    value: string
  ) => {
    onChangeDraft((prev) => ({
      ...prev,
      items: prev.items.map((item) => {
        if (item.id !== itemId) return item;
        const next = { ...item, [field]: value };
        if (field === 'amount') {
          next.manualAmount = true;
        } else if (field === 'qty' || field === 'unitPrice') {
          const q = parseFloat(field === 'qty' ? value : next.qty);
          const p = parseFloat(field === 'unitPrice' ? value : next.unitPrice);
          if (Number.isFinite(q) && Number.isFinite(p) && q > 0 && p >= 0) {
            next.amount = (q * p).toFixed(2);
            next.manualAmount = false;
          }
        }
        return next;
      }),
    }));
  };

  const handleAddItem = () => {
    onChangeDraft((prev) => ({
      ...prev,
      items: [
        ...prev.items,
        {
          id: `item_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
          description: '',
          qty: '1',
          unitPrice: '',
          amount: '',
          manualAmount: false,
        },
      ],
    }));
  };

  const handleRemoveItem = (itemId: string) => {
    onChangeDraft((prev) => {
      if (prev.items.length <= 1) {
        return {
          ...prev,
          items: [
            {
              id: prev.items[0].id,
              description: '',
              qty: '1',
              unitPrice: '',
              amount: '',
              manualAmount: false,
            },
          ],
        };
      }
      return { ...prev, items: prev.items.filter((i) => i.id !== itemId) };
    });
  };

  const activeTemplateMeta =
    TEMPLATE_OPTIONS.find((t) => t.id === draft.templateId) ?? TEMPLATE_OPTIONS[0];

  return (
    <div className="grid grid-cols-1 xl:grid-cols-12 gap-6 items-start">
      {/* Left Editor Column */}
      <div className="xl:col-span-5 no-print space-y-4">
        <div className="bg-white rounded-xl border border-paper-300 p-5 space-y-5">
          {/* Header Row */}
          <div className="flex items-center justify-between gap-2 pb-3 border-b border-paper-200">
            <div>
              <h2 className="text-base font-semibold text-ink-950">
                {draft.isNonGst ? 'New Bill (Without GST)' : 'New Tax Invoice'}
              </h2>
              <p className="text-xs text-ink-500">
                {draft.viewingHistoryId
                  ? 'Viewing saved bill — edits update preview'
                  : 'Fill details below; A4 preview updates live'}
              </p>
            </div>
            <button
              type="button"
              onClick={onResetDraft}
              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium border border-paper-300 text-ink-700 hover:bg-paper-100 transition"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              New Blank
            </button>
          </div>

          {/* GST vs Without GST Mode Switcher */}
          <div className="space-y-1.5">
            <div className="grid grid-cols-2 gap-1.5 p-1 rounded-lg bg-paper-100 border border-paper-300">
              <button
                type="button"
                onClick={() => handleToggleBillMode(false)}
                className={`py-2 px-3 rounded-md text-xs font-semibold transition ${
                  !draft.isNonGst
                    ? 'bg-ink-900 text-white shadow-sm'
                    : 'text-ink-600 hover:text-ink-950'
                }`}
              >
                GST Invoice
              </button>
              <button
                type="button"
                onClick={() => handleToggleBillMode(true)}
                className={`py-2 px-3 rounded-md text-xs font-semibold transition ${
                  draft.isNonGst
                    ? 'bg-ink-900 text-white shadow-sm'
                    : 'text-ink-600 hover:text-ink-950'
                }`}
              >
                Without GST
              </button>
            </div>
            <p className="text-[11px] text-ink-500">
              {draft.isNonGst
                ? `Hides GSTIN and all tax rows on the PDF. Uses separate ${profile.nonGstPrefix || 'BILL'} numbering.`
                : `Includes GSTIN and tax rows using your ${profile.invPrefix || 'INV'} invoice sequence.`}
            </p>
          </div>

          {/* Invoice Number & Dates */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <div className="flex items-center justify-between mb-1">
                <label className="text-xs font-medium text-ink-700">
                  {draft.isNonGst ? 'Bill Number' : 'Invoice Number'}
                </label>
                <button
                  type="button"
                  onClick={() => setUnlockBillNo((v) => !v)}
                  className="inline-flex items-center gap-1 text-[11px] font-medium text-umber-600 hover:text-umber-700"
                >
                  {unlockBillNo ? <Unlock className="w-3 h-3" /> : <Lock className="w-3 h-3" />}
                  {unlockBillNo ? 'Lock' : 'Edit'}
                </button>
              </div>
              <input
                type="text"
                value={draft.invoiceNo}
                readOnly={!unlockBillNo}
                onChange={(e) =>
                  onChangeDraft((prev) => ({ ...prev, invoiceNo: e.target.value }))
                }
                className={`w-full px-3 py-2 text-sm font-mono rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900 ${
                  unlockBillNo ? 'bg-white text-ink-950' : 'bg-paper-100 text-ink-700'
                }`}
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-ink-700 mb-1">
                {draft.isNonGst ? 'Bill Date' : 'Invoice Date'}
              </label>
              <input
                type="date"
                value={draft.date}
                onChange={(e) => onChangeDraft((prev) => ({ ...prev, date: e.target.value }))}
                className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300 bg-white text-ink-950 focus:outline-none focus:ring-2 focus:ring-ink-900"
              />
            </div>
          </div>

          {/* Currency & Tax Preset Selector */}
          <div className="bg-paper-50 border border-paper-300 rounded-lg p-3.5 space-y-3">
            <div className={`grid grid-cols-1 ${draft.isNonGst ? '' : 'sm:grid-cols-2'} gap-2.5`}>
              {!draft.isNonGst && (
                <div>
                  <label className="block text-[11px] font-semibold uppercase tracking-wide text-ink-500 mb-1">
                    Regional Tax Preset
                  </label>
                  <select
                    defaultValue=""
                    onChange={(e) => handlePresetChange(e.target.value)}
                    className="w-full px-2.5 py-1.5 text-xs rounded-lg border border-paper-300 bg-white text-ink-900 focus:outline-none focus:ring-2 focus:ring-ink-900"
                  >
                    <option value="" disabled>
                      Apply a tax preset...
                    </option>
                    {BUILTIN_TAX_PRESETS.map((preset) => (
                      <option key={preset.id} value={preset.id}>
                        {preset.name}
                      </option>
                    ))}
                  </select>
                </div>
              )}
              <div>
                <label className="block text-[11px] font-semibold uppercase tracking-wide text-ink-500 mb-1">
                  Currency
                </label>
                <select
                  value={draft.currencyCode}
                  onChange={(e) =>
                    onChangeDraft((prev) => ({ ...prev, currencyCode: e.target.value }))
                  }
                  className="w-full px-2.5 py-1.5 text-xs rounded-lg border border-paper-300 bg-white text-ink-900 focus:outline-none focus:ring-2 focus:ring-ink-900"
                >
                  {SUPPORTED_CURRENCIES.map((c) => (
                    <option key={c.code} value={c.code}>
                      {c.code} ({c.symbol.trim()}) — {c.name}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {!draft.isNonGst && (
              <>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
              <div>
                <label className="block text-[10px] uppercase text-ink-500 mb-0.5">Tax 1</label>
                <input
                  type="text"
                  value={draft.tax1Label}
                  onChange={(e) =>
                    onChangeDraft((prev) => ({ ...prev, tax1Label: e.target.value }))
                  }
                  className="w-full px-2 py-1 text-xs rounded border border-paper-300 bg-white"
                />
              </div>
              <div>
                <label className="block text-[10px] uppercase text-ink-500 mb-0.5">Rate %</label>
                <input
                  type="number"
                  step="0.5"
                  min="0"
                  max="100"
                  value={draft.tax1Rate}
                  onChange={(e) =>
                    onChangeDraft((prev) => ({
                      ...prev,
                      tax1Rate: parseFloat(e.target.value) || 0,
                    }))
                  }
                  className="w-full px-2 py-1 text-xs rounded border border-paper-300 bg-white tabular-nums"
                />
              </div>
              {draft.useDualTax && (
                <>
                  <div>
                    <label className="block text-[10px] uppercase text-ink-500 mb-0.5">Tax 2</label>
                    <input
                      type="text"
                      value={draft.tax2Label}
                      onChange={(e) =>
                        onChangeDraft((prev) => ({ ...prev, tax2Label: e.target.value }))
                      }
                      className="w-full px-2 py-1 text-xs rounded border border-paper-300 bg-white"
                    />
                  </div>
                  <div>
                    <label className="block text-[10px] uppercase text-ink-500 mb-0.5">Rate %</label>
                    <input
                      type="number"
                      step="0.5"
                      min="0"
                      max="100"
                      value={draft.tax2Rate}
                      onChange={(e) =>
                        onChangeDraft((prev) => ({
                          ...prev,
                          tax2Rate: parseFloat(e.target.value) || 0,
                        }))
                      }
                      className="w-full px-2 py-1 text-xs rounded border border-paper-300 bg-white tabular-nums"
                    />
                  </div>
                </>
              )}
            </div>

                <label className="inline-flex items-center gap-2 text-xs text-ink-700 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={draft.useDualTax}
                    onChange={(e) =>
                      onChangeDraft((prev) => ({
                        ...prev,
                        useDualTax: e.target.checked,
                        tax2Label: e.target.checked ? prev.tax2Label || 'SGST' : '',
                        tax2Rate: e.target.checked ? (prev.tax2Rate || 9) : 0,
                      }))
                    }
                    className="rounded border-paper-300 text-ink-900 focus:ring-ink-900"
                  />
                  <span>Use split dual tax (e.g., CGST + SGST)</span>
                </label>
              </>
            )}
          </div>

          {/* Client Details */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-500">
                Client Details (Ref to)
              </h3>
              <div className="flex items-center gap-2">
                {clients.length > 0 && (
                  <select
                    defaultValue=""
                    onChange={(e) => handleSelectClient(e.target.value)}
                    className="px-2 py-1 text-xs rounded-md border border-paper-300 bg-white text-ink-800 max-w-[160px]"
                  >
                    <option value="" disabled>
                      Autofill client...
                    </option>
                    {clients.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.accountName}
                      </option>
                    ))}
                  </select>
                )}
                <button
                  type="button"
                  onClick={onSaveClientFromDraft}
                  className="inline-flex items-center gap-1 px-2 py-1 text-xs font-medium rounded-md border border-paper-300 text-ink-800 hover:bg-paper-100 transition"
                >
                  <UserPlus className="w-3.5 h-3.5" />
                  Save
                </button>
              </div>
            </div>

            <input
              type="text"
              placeholder="Client / Account Name *"
              value={draft.ref.accountName}
              onChange={(e) =>
                onChangeDraft((prev) => ({
                  ...prev,
                  ref: { ...prev.ref, accountName: e.target.value },
                }))
              }
              className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900"
            />
            <textarea
              rows={2}
              placeholder="Registered Address"
              value={draft.ref.registeredAddress}
              onChange={(e) =>
                onChangeDraft((prev) => ({
                  ...prev,
                  ref: { ...prev.ref, registeredAddress: e.target.value },
                }))
              }
              className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900"
            />
            <div className={`grid grid-cols-1 ${draft.isNonGst ? '' : 'sm:grid-cols-2'} gap-2.5`}>
              {!draft.isNonGst && (
                <div>
                  <input
                    type="text"
                    placeholder="Client GSTIN (15 chars)"
                    value={draft.ref.gstNo}
                    onChange={(e) =>
                      onChangeDraft((prev) => ({
                        ...prev,
                        ref: { ...prev.ref, gstNo: e.target.value.toUpperCase() },
                      }))
                    }
                    className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900"
                  />
                  {gstinErr && <p className="text-[11px] text-red-700 mt-0.5">{gstinErr}</p>}
                </div>
              )}
              <div>
                <input
                  type="text"
                  placeholder="Client PAN (10 chars)"
                  value={draft.ref.pan}
                  onChange={(e) =>
                    onChangeDraft((prev) => ({
                      ...prev,
                      ref: { ...prev.ref, pan: e.target.value.toUpperCase() },
                    }))
                  }
                  className="w-full px-3 py-2 text-sm font-mono uppercase rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900"
                />
                {panErr && <p className="text-[11px] text-red-700 mt-0.5">{panErr}</p>}
              </div>
            </div>
            <input
              type="text"
              placeholder="Shipping Address (optional)"
              value={draft.ref.shippingAddress}
              onChange={(e) =>
                onChangeDraft((prev) => ({
                  ...prev,
                  ref: { ...prev.ref, shippingAddress: e.target.value },
                }))
              }
              className="w-full px-3 py-2 text-sm rounded-lg border border-paper-300 focus:outline-none focus:ring-2 focus:ring-ink-900"
            />
          </div>

          {/* Line Items */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-500">
                Line Items
              </h3>
              <button
                type="button"
                onClick={handleAddItem}
                className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-medium rounded-md bg-ink-900 text-white hover:bg-ink-800 transition"
              >
                <Plus className="w-3.5 h-3.5" />
                Add Row
              </button>
            </div>

            <div className="space-y-2.5">
              {draft.items.map((item, idx) => (
                <div
                  key={item.id}
                  className="bg-paper-50 border border-paper-300 rounded-lg p-3 space-y-2"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold text-ink-500">Item #{idx + 1}</span>
                    <button
                      type="button"
                      onClick={() => handleRemoveItem(item.id)}
                      className="text-ink-400 hover:text-red-700 transition"
                      aria-label="Remove item"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                  <input
                    type="text"
                    placeholder="Description of goods or services"
                    value={item.description}
                    onChange={(e) => handleItemChange(item.id, 'description', e.target.value)}
                    className="w-full px-2.5 py-1.5 text-sm rounded-md border border-paper-300 bg-white focus:outline-none focus:ring-2 focus:ring-ink-900"
                  />
                  <div className="grid grid-cols-3 gap-2">
                    <div>
                      <label className="block text-[10px] uppercase text-ink-500 mb-0.5">Qty</label>
                      <input
                        type="number"
                        step="any"
                        min="0"
                        placeholder="1"
                        value={item.qty}
                        onChange={(e) => handleItemChange(item.id, 'qty', e.target.value)}
                        className="w-full px-2 py-1.5 text-xs rounded-md border border-paper-300 bg-white tabular-nums"
                      />
                    </div>
                    <div>
                      <label className="block text-[10px] uppercase text-ink-500 mb-0.5">
                        Unit Price
                      </label>
                      <input
                        type="number"
                        step="any"
                        min="0"
                        placeholder="0.00"
                        value={item.unitPrice}
                        onChange={(e) => handleItemChange(item.id, 'unitPrice', e.target.value)}
                        className="w-full px-2 py-1.5 text-xs rounded-md border border-paper-300 bg-white tabular-nums"
                      />
                    </div>
                    <div>
                      <label className="block text-[10px] uppercase text-ink-500 mb-0.5">
                        Amount
                      </label>
                      <input
                        type="number"
                        step="any"
                        min="0"
                        placeholder="0.00"
                        value={item.amount}
                        onChange={(e) => handleItemChange(item.id, 'amount', e.target.value)}
                        className="w-full px-2 py-1.5 text-xs font-semibold rounded-md border border-paper-300 bg-white tabular-nums"
                      />
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Live Totals Breakdown */}
          <div className="pt-3 border-t border-paper-200 space-y-2 text-sm">
            <div className="flex justify-between text-ink-600">
              <span>Subtotal</span>
              <span className="font-medium text-ink-950 tabular-nums">
                {formatMoney(totals.subtotal, draft.currencyCode)}
              </span>
            </div>
            {!draft.isNonGst && draft.tax1Rate > 0 && (
              <div className="flex justify-between text-ink-700">
                <span>
                  {draft.tax1Label} @ {formatRate(draft.tax1Rate)}
                </span>
                <span className="font-medium tabular-nums">
                  {formatMoney(totals.tax1Amount, draft.currencyCode)}
                </span>
              </div>
            )}
            {!draft.isNonGst && draft.useDualTax && draft.tax2Rate > 0 && (
              <div className="flex justify-between text-ink-700">
                <span>
                  {draft.tax2Label} @ {formatRate(draft.tax2Rate)}
                </span>
                <span className="font-medium tabular-nums">
                  {formatMoney(totals.tax2Amount, draft.currencyCode)}
                </span>
              </div>
            )}
            <div className="flex items-center justify-between pt-1">
              <label className="inline-flex items-center gap-2 text-xs text-ink-600 cursor-pointer">
                <input
                  type="checkbox"
                  checked={draft.roundOff}
                  onChange={(e) =>
                    onChangeDraft((prev) => ({ ...prev, roundOff: e.target.checked }))
                  }
                  className="rounded border-paper-300 text-ink-900 focus:ring-ink-900"
                />
                <span>Round grand total to nearest whole unit</span>
              </label>
            </div>
            <div className="flex justify-between items-center pt-2.5 border-t border-paper-300 text-base font-bold text-ink-950">
              <span>Grand Total</span>
              <span className="tabular-nums">
                {formatMoney(totals.grandTotal, draft.currencyCode, draft.roundOff ? 0 : 2)}
              </span>
            </div>
            <div className="bg-paper-100 rounded-lg p-2.5 border border-paper-300">
              <span className="block text-[10px] uppercase tracking-wider text-ink-500 font-semibold">
                Amount in Words
              </span>
              <span className="text-xs font-medium text-ink-900">{totals.words}</span>
            </div>
          </div>

          {/* Primary Actions */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 pt-1">
            <button
              type="button"
              onClick={onIssueAndPrint}
              className="w-full px-4 py-2.5 rounded-lg text-sm font-semibold bg-ink-900 hover:bg-ink-800 text-white transition flex items-center justify-center gap-2"
            >
              <FileCheck2 className="w-4 h-4" />
              Issue Bill &amp; Save PDF
            </button>
            <button
              type="button"
              onClick={onPrintOnly}
              className="w-full px-4 py-2.5 rounded-lg text-sm font-medium bg-white hover:bg-paper-100 text-ink-900 border border-paper-300 transition flex items-center justify-center gap-2"
            >
              <Printer className="w-4 h-4" />
              Print Preview Only
            </button>
          </div>
        </div>
      </div>

      {/* Right Live A4 Preview + Template Switcher */}
      <div className="xl:col-span-7 print-only-container space-y-3">
        <div className="no-print bg-white rounded-xl border border-paper-300 p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <div className="text-[11px] font-semibold uppercase tracking-wider text-ink-500">
              Bill Template
            </div>
            <div className="text-xs text-ink-700 mt-0.5">{activeTemplateMeta.description}</div>
          </div>
          <div className="flex flex-wrap gap-1.5">
            {TEMPLATE_OPTIONS.map((tpl) => {
              const selected = draft.templateId === tpl.id;
              return (
                <button
                  key={tpl.id}
                  type="button"
                  onClick={() =>
                    onChangeDraft((prev) => ({
                      ...prev,
                      templateId: tpl.id as InvoiceTemplateId,
                    }))
                  }
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition ${
                    selected
                      ? 'bg-ink-900 text-white border-ink-900'
                      : 'bg-paper-50 text-ink-700 border-paper-300 hover:bg-paper-200'
                  }`}
                >
                  {tpl.label}
                </button>
              );
            })}
          </div>
        </div>

        <InvoicePreview profile={profile} bill={draft} />
      </div>
    </div>
  );
}
