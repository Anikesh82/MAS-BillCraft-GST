'use client';

import React from 'react';
import { BusinessProfile, DraftBill } from '@/lib/types';
import {
  calculateBillTotals,
  formatClientBlock,
  formatCompact,
  formatDateDMY,
  formatMoney,
  formatNumber,
  formatRate,
  getCurrencyMeta,
} from '@/lib/billingMath';

interface InvoicePreviewProps {
  profile: BusinessProfile;
  bill: DraftBill;
}

function getMonogram(companyName: string): string {
  const words = (companyName || 'MAS')
    .trim()
    .split(/\s+/)
    .filter(Boolean);
  if (words.length === 0) return 'MAS';
  if (words.length === 1) return words[0].slice(0, 3).toUpperCase();
  return words
    .slice(0, 3)
    .map((w) => w[0])
    .join('')
    .toUpperCase();
}

export function InvoicePreview({ profile, bill }: InvoicePreviewProps) {
  const totals = calculateBillTotals(bill);
  const currency = getCurrencyMeta(bill.currencyCode);
  const validItems = bill.items.filter(
    (item) =>
      item.description.trim() !== '' ||
      (parseFloat(item.amount) || 0) > 0 ||
      (parseFloat(item.unitPrice) || 0) > 0
  );

  if (bill.templateId === 'modern_ledger') {
    return (
      <ModernLedgerTemplate
        profile={profile}
        bill={bill}
        totals={totals}
        currencySymbol={currency.symbol}
        validItems={validItems}
      />
    );
  }

  if (bill.templateId === 'minimal_executive') {
    return (
      <MinimalExecutiveTemplate
        profile={profile}
        bill={bill}
        totals={totals}
        currencySymbol={currency.symbol}
        validItems={validItems}
      />
    );
  }

  return (
    <ClassicBorderedTemplate
      profile={profile}
      bill={bill}
      totals={totals}
      currencySymbol={currency.symbol}
      validItems={validItems}
    />
  );
}

interface TemplateRenderProps {
  profile: BusinessProfile;
  bill: DraftBill;
  totals: ReturnType<typeof calculateBillTotals>;
  currencySymbol: string;
  validItems: DraftBill['items'];
}

function VoidStampOverlay() {
  return (
    <div
      className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center"
      aria-label="Void invoice stamp"
    >
      <div className="-rotate-12 border-[3px] border-red-800/45 bg-white/70 px-6 py-2 text-2xl font-bold tracking-[0.28em] text-red-800/55 uppercase">
        VOID / CANCELLED
      </div>
    </div>
  );
}

/**
 * DEFAULT TEMPLATE: Exact Bordered GST Tax Invoice Layout
 * Preserves every border, ratio, watermark layer, CGST/SGST row, and terms/signature layout.
 */
function ClassicBorderedTemplate({
  profile,
  bill,
  totals,
  currencySymbol,
  validItems,
}: TemplateRenderProps) {
  const companyDisplay = profile.companyName.trim() || 'YOUR COMPANY NAME';
  const companyAddress = profile.address.trim() || 'REGISTERED BUSINESS ADDRESS';
  const isNonGst = Boolean(bill.isNonGst);
  const client = formatClientBlock(bill.ref);
  const taxParts: string[] = [];
  if (client.pan) taxParts.push(`PAN NO – ${client.pan}`);
  if (!isNonGst && client.gstNo) {
    taxParts.push(`GST NO – ${client.gstNo}`);
  }

  const spacerHeight = Math.max(40, 195 - validItems.length * 26);

  return (
    <div className="invoice-sheet-wrap">
      <div className="invoice-paper relative" id="invoicePaper">
        {bill.status === 'VOID' && <VoidStampOverlay />}
        <div className="inv-frame">
          {/* Row 1: Header */}
          <div className="inv-header">
            <div className="inv-header-top">
              <div>{isNonGst ? '' : `GST NO. ${profile.gstNo.trim() || '—'}`}</div>
              <div>DATE: {formatDateDMY(bill.date)}</div>
            </div>
            <div className="inv-company-block">
              <div className="inv-company-name">{companyDisplay}</div>
              <p className="inv-company-sub">{companyAddress}</p>
              <p className="inv-company-sub">
                EMAIL- {profile.email.trim() || '—'} | MOB. No. {profile.phone.trim() || '—'}
              </p>
            </div>
          </div>

          {/* Row 2: Invoice No */}
          <div className="inv-number-bar">INVOICE: {bill.invoiceNo || '—'}</div>

          {/* Row 3: Ref To */}
          <div className="inv-ref-block">
            <div className="inv-ref-title">Ref to:</div>
            <p className="inv-ref-line">
              Account Name &ndash; {client.accountName || '—'}
            </p>
            <p className="inv-ref-line">
              Registered Address &ndash; {client.registeredAddress || '—'}
            </p>
            {taxParts.length > 0 && <p className="inv-ref-line">{taxParts.join(' | ')}</p>}
            {client.distinctShippingAddress && (
              <p className="inv-ref-line">
                Shipping Address &ndash; {client.distinctShippingAddress}
              </p>
            )}
          </div>

          {/* Row 4-6: Unified Items & Totals Table */}
          <div className="inv-table-area">
            <div className="inv-watermark-layer">
              {profile.watermarkDataUrl ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={profile.watermarkDataUrl}
                  alt="Company watermark"
                  className="inv-watermark-img"
                />
              ) : (
                <div className="inv-watermark-text">
                  <div className="inv-watermark-monogram">{getMonogram(companyDisplay)}</div>
                  <div className="inv-watermark-brand">{companyDisplay}</div>
                </div>
              )}
            </div>

            <table className="inv-table">
              <colgroup>
                <col style={{ width: '7%' }} />
                <col style={{ width: '45%' }} />
                <col style={{ width: '14%' }} />
                <col style={{ width: '16%' }} />
                <col style={{ width: '18%' }} />
              </colgroup>
              <thead>
                <tr>
                  <th>S.No</th>
                  <th>Description</th>
                  <th>Qty</th>
                  <th>Unit Price</th>
                  <th>Amount</th>
                </tr>
              </thead>
              <tbody>
                {validItems.length === 0 ? (
                  <tr className="inv-item-row">
                    <td className="text-center">1</td>
                    <td className="text-neutral-400 italic">Item description will appear here</td>
                    <td className="text-center">—</td>
                    <td className="text-right">—</td>
                    <td className="text-right">0.00</td>
                  </tr>
                ) : (
                  validItems.map((item, idx) => {
                    const qtyVal = parseFloat(item.qty);
                    const rateVal = parseFloat(item.unitPrice);
                    const amtVal = parseFloat(item.amount) || 0;
                    return (
                      <tr key={item.id} className="inv-item-row">
                        <td className="text-center">{idx + 1}</td>
                        <td className="whitespace-pre-wrap">{item.description || '—'}</td>
                        <td className="text-center">
                          {Number.isFinite(qtyVal) && qtyVal > 0 ? formatCompact(qtyVal) : '—'}
                        </td>
                        <td className="text-right tabular-nums">
                          {Number.isFinite(rateVal) && rateVal > 0
                            ? formatNumber(rateVal, bill.currencyCode, 2)
                            : '—'}
                        </td>
                        <td className="text-right tabular-nums">
                          {formatNumber(amtVal, bill.currencyCode, 2)}
                        </td>
                      </tr>
                    );
                  })
                )}

                {/* Vertical spacer preserving exact A4 visual proportion */}
                <tr className="inv-spacer-row">
                  <td style={{ height: `${spacerHeight}px` }} />
                  <td style={{ height: `${spacerHeight}px` }} />
                  <td style={{ height: `${spacerHeight}px` }} />
                  <td style={{ height: `${spacerHeight}px` }} />
                  <td style={{ height: `${spacerHeight}px` }} />
                </tr>

                {/* Subtotal */}
                <tr className="inv-total-row">
                  <td className="inv-blank-left" colSpan={3} />
                  <td className="inv-total-label">Total</td>
                  <td className="inv-total-val tabular-nums">
                    {formatNumber(totals.subtotal, bill.currencyCode, 2)}
                  </td>
                </tr>

                {/* Tax Row 1 (CGST / IGST / VAT) */}
                {!isNonGst && bill.tax1Rate > 0 && (
                  <tr className="inv-tax-row">
                    <td colSpan={3} style={{ borderBottom: 'none' }} />
                    <td className="inv-tax-label">
                      {bill.tax1Label || 'CGST'}@{formatRate(bill.tax1Rate)}
                    </td>
                    <td className="inv-tax-val tabular-nums">
                      {formatNumber(totals.tax1Amount, bill.currencyCode, 2)}
                    </td>
                  </tr>
                )}

                {/* Tax Row 2 (SGST) */}
                {!isNonGst && bill.useDualTax && bill.tax2Rate > 0 && (
                  <tr className="inv-tax-row">
                    <td colSpan={3} style={{ borderBottom: 'none' }} />
                    <td className="inv-tax-label">
                      {bill.tax2Label || 'SGST'}@{formatRate(bill.tax2Rate)}
                    </td>
                    <td className="inv-tax-val tabular-nums">
                      {formatNumber(totals.tax2Amount, bill.currencyCode, 2)}
                    </td>
                  </tr>
                )}

                {/* Optional Round Off */}
                {bill.roundOff && Math.abs(totals.roundDiff) >= 0.005 && (
                  <tr className="inv-tax-row">
                    <td colSpan={3} style={{ borderBottom: 'none' }} />
                    <td className="inv-tax-label" style={{ color: '#444444' }}>
                      Round Off
                    </td>
                    <td className="inv-tax-val tabular-nums">
                      {totals.roundDiff > 0 ? '+' : ''}
                      {formatNumber(totals.roundDiff, bill.currencyCode, 2)}
                    </td>
                  </tr>
                )}

                {/* Grand Total Row with Amount in Words */}
                <tr className="inv-grand-row">
                  <td colSpan={3} className="inv-words-cell">
                    <strong>Amount in Words:</strong> {totals.words}
                  </td>
                  <td className="inv-grand-label">
                    {isNonGst ? 'Total Amount' : 'Total Amount Inclusive of Tax'}
                  </td>
                  <td>
                    <div className="inv-grand-val tabular-nums">
                      <span>{currencySymbol.trim()}</span>
                      <span>
                        {formatNumber(totals.grandTotal, bill.currencyCode, bill.roundOff ? 0 : 2)}
                      </span>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          {/* Row 7: Terms & Authorised Signature */}
          <div className="inv-terms-box">
            <div className="inv-terms-list">
              <div className="inv-terms-heading">Terms &amp; Conditions:</div>
              {profile.terms.map((term, i) => (
                <p key={i} className="inv-terms-item">
                  {i + 1}. {term}
                </p>
              ))}
            </div>
            <div className="inv-sig-block">
              {profile.signatureDataUrl && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={profile.signatureDataUrl}
                  alt="Authorised Signature"
                  className="inv-sig-img"
                />
              )}
              <div className="inv-sig-label">{profile.signatoryLabel || 'Authorised Signature'}</div>
            </div>
          </div>

          {/* Row 8: Footer */}
          <div className="inv-footer">
            <div>Thank you for your business with {companyDisplay}</div>
            <div>
              FOR SUPPORT CONTACT | PHONE:{' '}
              {profile.supportPhone.trim() || profile.phone.trim() || '—'} | E-MAIL:{' '}
              {profile.supportEmail.trim() || profile.email.trim() || '—'}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

/**
 * OPTIONAL TEMPLATE 2: Modern Clean Ledger
 * Matte charcoal header bar, structured 2-column billing block, warm-paper GST summary.
 */
function ModernLedgerTemplate({
  profile,
  bill,
  totals,
  validItems,
}: TemplateRenderProps) {
  const companyDisplay = profile.companyName.trim() || 'YOUR COMPANY NAME';
  const isNonGst = Boolean(bill.isNonGst);
  const client = formatClientBlock(bill.ref);
  return (
    <div className="invoice-sheet-wrap">
      <div className="invoice-paper relative !p-0 overflow-hidden" id="invoicePaper">
        {bill.status === 'VOID' && <VoidStampOverlay />}
        {/* Matte Charcoal Header Band */}
        <div className="bg-ink-950 text-paper-100 px-8 py-6 flex justify-between items-start gap-6">
          <div className="max-w-[64%]">
            <h2 className="text-xl font-bold tracking-tight uppercase text-white">
              {companyDisplay}
            </h2>
            {profile.address.trim() && (
              <p className="text-[11px] text-paper-300 mt-1 leading-relaxed">{profile.address}</p>
            )}
            <p className="text-[11px] text-paper-300 mt-1">
              {profile.email.trim() && <span>{profile.email}</span>}
              {profile.email.trim() && profile.phone.trim() && <span> &bull; </span>}
              {profile.phone.trim() && <span>{profile.phone}</span>}
            </p>
            {!isNonGst && profile.gstNo.trim() && (
              <p className="text-[11px] font-mono text-paper-200 mt-1.5">
                GSTIN: {profile.gstNo.toUpperCase()}
              </p>
            )}
          </div>
          <div className="text-right shrink-0">
            <span className="inline-block text-[10px] font-semibold uppercase tracking-[0.2em] text-paper-300">
              {isNonGst ? 'Invoice' : 'Tax Invoice'}
            </span>
            <div className="text-lg font-mono font-bold text-white mt-1">{bill.invoiceNo}</div>
            <div className="text-[11px] text-paper-300 mt-2 space-y-0.5">
              <div>Date: {formatDateDMY(bill.date)}</div>
              {bill.dueDate && <div>Due: {formatDateDMY(bill.dueDate)}</div>}
            </div>
          </div>
        </div>

        <div className="px-8 py-6 space-y-6 bg-white text-ink-950">
          {/* Two-Column Client & Supply Block */}
          <div className="grid grid-cols-2 gap-6 bg-paper-50 border border-paper-300 rounded-md p-4 text-xs">
            <div>
              <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-500 mb-1">
                Billed To
              </div>
              <div className="font-bold text-sm text-ink-950">
                {client.accountName || 'Client Name'}
              </div>
              {client.registeredAddress && (
                <p className="text-ink-600 mt-1 leading-relaxed">{client.registeredAddress}</p>
              )}
              <div className="mt-1.5 space-y-0.5 font-mono text-[11px] text-ink-700">
                {!isNonGst && client.gstNo && <div>GSTIN: {client.gstNo}</div>}
                {client.pan && <div>PAN: {client.pan}</div>}
              </div>
            </div>
            <div>
              <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-500 mb-1">
                Shipping / Supply Details
              </div>
              <p className="text-ink-700 leading-relaxed">
                {client.distinctShippingAddress || 'Same as registered billing address'}
              </p>
              <div className="mt-2 text-[11px] text-ink-500">
                Currency: <strong className="text-ink-900">{bill.currencyCode}</strong>
              </div>
            </div>
          </div>

          {/* Clean Ledger Items Table */}
          <table className="w-full border-collapse text-xs">
            <thead>
              <tr className="border-y-2 border-ink-900 text-ink-700 uppercase text-[10px] tracking-wider">
                <th className="py-2.5 px-2 text-center w-10">#</th>
                <th className="py-2.5 px-2 text-left">Description</th>
                <th className="py-2.5 px-2 text-center w-16">Qty</th>
                <th className="py-2.5 px-2 text-right w-28">Unit Price</th>
                <th className="py-2.5 px-2 text-right w-28">Amount</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-paper-200">
              {validItems.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-6 text-center text-ink-400 italic">
                    Add line items to populate this ledger
                  </td>
                </tr>
              ) : (
                validItems.map((item, i) => (
                  <tr key={item.id}>
                    <td className="py-2.5 px-2 text-center text-ink-500">{i + 1}</td>
                    <td className="py-2.5 px-2 text-ink-950 font-medium whitespace-pre-wrap">
                      {item.description || '—'}
                    </td>
                    <td className="py-2.5 px-2 text-center text-ink-700">
                      {parseFloat(item.qty) > 0 ? formatCompact(item.qty) : '—'}
                    </td>
                    <td className="py-2.5 px-2 text-right tabular-nums text-ink-700">
                      {parseFloat(item.unitPrice) > 0
                        ? formatNumber(parseFloat(item.unitPrice), bill.currencyCode, 2)
                        : '—'}
                    </td>
                    <td className="py-2.5 px-2 text-right tabular-nums font-semibold text-ink-950">
                      {formatNumber(parseFloat(item.amount) || 0, bill.currencyCode, 2)}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>

          {/* Summary & Amount in Words */}
          <div className="grid grid-cols-12 gap-6 pt-2 items-start">
            <div className="col-span-7 space-y-3">
              <div className="bg-paper-50 border border-paper-300 rounded-md p-3">
                <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-500">
                  Amount in Words
                </div>
                <div className="text-xs font-medium text-ink-900 mt-1">{totals.words}</div>
              </div>
              <div className="text-[10px] text-ink-600 leading-relaxed">
                <div className="font-semibold uppercase tracking-wider text-ink-700 mb-1">
                  Terms &amp; Conditions
                </div>
                {profile.terms.map((t, idx) => (
                  <p key={idx} className="m-0">
                    {idx + 1}. {t}
                  </p>
                ))}
              </div>
            </div>

            <div className="col-span-5 bg-paper-50 border border-paper-300 rounded-md p-4 space-y-2 text-xs">
              <div className="flex justify-between text-ink-700">
                <span>Subtotal</span>
                <span className="tabular-nums font-medium">
                  {formatMoney(totals.subtotal, bill.currencyCode)}
                </span>
              </div>
              {!isNonGst && bill.tax1Rate > 0 && (
                <div className="flex justify-between text-ink-700">
                  <span>
                    {bill.tax1Label} ({formatRate(bill.tax1Rate)})
                  </span>
                  <span className="tabular-nums">
                    {formatMoney(totals.tax1Amount, bill.currencyCode)}
                  </span>
                </div>
              )}
              {!isNonGst && bill.useDualTax && bill.tax2Rate > 0 && (
                <div className="flex justify-between text-ink-700">
                  <span>
                    {bill.tax2Label} ({formatRate(bill.tax2Rate)})
                  </span>
                  <span className="tabular-nums">
                    {formatMoney(totals.tax2Amount, bill.currencyCode)}
                  </span>
                </div>
              )}
              {bill.roundOff && Math.abs(totals.roundDiff) >= 0.005 && (
                <div className="flex justify-between text-ink-500">
                  <span>Round Off</span>
                  <span className="tabular-nums">
                    {totals.roundDiff > 0 ? '+' : ''}
                    {formatNumber(totals.roundDiff, bill.currencyCode, 2)}
                  </span>
                </div>
              )}
              <div className="pt-2.5 mt-2 border-t border-ink-900 flex justify-between items-baseline">
                <span className="font-bold text-ink-950 uppercase text-[11px]">Grand Total</span>
                <span className="text-base font-bold tabular-nums text-ink-950">
                  {formatMoney(totals.grandTotal, bill.currencyCode, bill.roundOff ? 0 : 2)}
                </span>
              </div>
            </div>
          </div>

          {/* Signature & Footer */}
          <div className="pt-4 border-t border-paper-300 flex justify-between items-end text-[10px] text-ink-500">
            <div>
              <div className="font-medium text-ink-700">
                Thank you for your business with {companyDisplay}.
              </div>
              <div>
                Support: {profile.supportPhone.trim() || profile.phone.trim() || '—'} |{' '}
                {profile.supportEmail.trim() || profile.email.trim() || '—'}
              </div>
            </div>
            <div className="text-right">
              {profile.signatureDataUrl && (
                // eslint-disable-next-line @next/next/no-img-element
                <img
                  src={profile.signatureDataUrl}
                  alt="Authorised Signature"
                  className="max-h-10 ml-auto mb-1 object-contain"
                />
              )}
              <div className="border-t border-ink-400 pt-1 px-4 font-semibold text-ink-900">
                {profile.signatoryLabel || 'Authorised Signature'}
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

/**
 * OPTIONAL TEMPLATE 3: Minimal Executive
 * High-whitespace editorial typography with crisp hairline rules and warm umber accent.
 */
function MinimalExecutiveTemplate({
  profile,
  bill,
  totals,
  validItems,
}: TemplateRenderProps) {
  const companyDisplay = profile.companyName.trim() || 'YOUR COMPANY NAME';
  const isNonGst = Boolean(bill.isNonGst);
  const client = formatClientBlock(bill.ref);
  return (
    <div className="invoice-sheet-wrap">
      <div className="invoice-paper relative !p-9 bg-white text-ink-950" id="invoicePaper">
        {bill.status === 'VOID' && <VoidStampOverlay />}
        {/* Minimal Editorial Top */}
        <div className="flex justify-between items-start pb-6 border-b border-ink-900">
          <div>
            <h2 className="text-2xl font-serif tracking-wide text-ink-950 uppercase">
              {companyDisplay}
            </h2>
            {profile.address.trim() && (
              <p className="text-[11px] text-ink-500 mt-1 max-w-md">{profile.address}</p>
            )}
            <p className="text-[11px] text-ink-500 mt-0.5">
              {!isNonGst && profile.gstNo.trim() && (
                <span>GSTIN {profile.gstNo.toUpperCase()} &bull; </span>
              )}
              {profile.email.trim() || '—'} &bull; {profile.phone.trim() || '—'}
            </p>
          </div>
          <div className="text-right">
            <div className="text-[10px] font-semibold uppercase tracking-[0.22em] text-umber-600">
              {isNonGst ? 'Invoice' : 'Tax Invoice'}
            </div>
            <div className="text-lg font-mono font-semibold text-ink-950 mt-1">
              {bill.invoiceNo}
            </div>
            <div className="text-xs text-ink-500 mt-1">{formatDateDMY(bill.date)}</div>
          </div>
        </div>

        {/* Client Block */}
        <div className="py-5 grid grid-cols-12 gap-4 text-xs border-b border-paper-300">
          <div className="col-span-7">
            <div className="text-[10px] uppercase tracking-[0.16em] text-ink-400 font-semibold">
              Prepared For
            </div>
            <div className="text-sm font-semibold text-ink-950 mt-1">
              {client.accountName || 'Client Name'}
            </div>
            {client.registeredAddress && (
              <p className="text-ink-600 mt-0.5 leading-relaxed">{client.registeredAddress}</p>
            )}
            {client.distinctShippingAddress && (
              <p className="text-ink-500 mt-1 text-[11px] leading-relaxed">
                Shipping: {client.distinctShippingAddress}
              </p>
            )}
          </div>
          <div className="col-span-5 text-right space-y-1 text-[11px] text-ink-600">
            {!isNonGst && client.gstNo && (
              <div>
                <span className="text-ink-400">GSTIN:</span>{' '}
                <span className="font-mono text-ink-900">{client.gstNo}</span>
              </div>
            )}
            {client.pan && (
              <div>
                <span className="text-ink-400">PAN:</span>{' '}
                <span className="font-mono text-ink-900">{client.pan}</span>
              </div>
            )}
            {bill.dueDate && (
              <div>
                <span className="text-ink-400">Due Date:</span>{' '}
                <span className="text-ink-900">{formatDateDMY(bill.dueDate)}</span>
              </div>
            )}
          </div>
        </div>

        {/* Line Items */}
        <div className="py-5">
          <table className="w-full border-collapse text-xs">
            <thead>
              <tr className="border-b border-paper-300 text-[10px] uppercase tracking-[0.14em] text-ink-400">
                <th className="py-2 text-left font-semibold w-8">No.</th>
                <th className="py-2 text-left font-semibold">Particulars</th>
                <th className="py-2 text-right font-semibold w-16">Qty</th>
                <th className="py-2 text-right font-semibold w-28">Rate</th>
                <th className="py-2 text-right font-semibold w-28">Total</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-paper-200">
              {validItems.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-8 text-center text-ink-400 italic">
                    No line items entered yet
                  </td>
                </tr>
              ) : (
                validItems.map((item, idx) => (
                  <tr key={item.id}>
                    <td className="py-3 text-ink-400 font-mono">{String(idx + 1).padStart(2, '0')}</td>
                    <td className="py-3 text-ink-900 whitespace-pre-wrap">{item.description || '—'}</td>
                    <td className="py-3 text-right text-ink-600 tabular-nums">
                      {parseFloat(item.qty) > 0 ? formatCompact(item.qty) : '—'}
                    </td>
                    <td className="py-3 text-right text-ink-600 tabular-nums">
                      {parseFloat(item.unitPrice) > 0
                        ? formatNumber(parseFloat(item.unitPrice), bill.currencyCode, 2)
                        : '—'}
                    </td>
                    <td className="py-3 text-right font-semibold text-ink-950 tabular-nums">
                      {formatNumber(parseFloat(item.amount) || 0, bill.currencyCode, 2)}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Totals */}
        <div className="flex justify-end pt-3 border-t border-paper-300">
          <div className="w-72 space-y-1.5 text-xs">
            <div className="flex justify-between text-ink-600">
              <span>{isNonGst ? 'Subtotal' : 'Taxable Value'}</span>
              <span className="tabular-nums">{formatMoney(totals.subtotal, bill.currencyCode)}</span>
            </div>
            {!isNonGst && bill.tax1Rate > 0 && (
              <div className="flex justify-between text-ink-600">
                <span>
                  {bill.tax1Label} @ {formatRate(bill.tax1Rate)}
                </span>
                <span className="tabular-nums">
                  {formatMoney(totals.tax1Amount, bill.currencyCode)}
                </span>
              </div>
            )}
            {!isNonGst && bill.useDualTax && bill.tax2Rate > 0 && (
              <div className="flex justify-between text-ink-600">
                <span>
                  {bill.tax2Label} @ {formatRate(bill.tax2Rate)}
                </span>
                <span className="tabular-nums">
                  {formatMoney(totals.tax2Amount, bill.currencyCode)}
                </span>
              </div>
            )}
            <div className="pt-2.5 mt-2 border-t-2 border-ink-950 flex justify-between items-baseline">
              <span className="text-[11px] font-semibold uppercase tracking-wider text-ink-950">
                Total Due
              </span>
              <span className="text-lg font-bold tabular-nums text-ink-950">
                {formatMoney(totals.grandTotal, bill.currencyCode, bill.roundOff ? 0 : 2)}
              </span>
            </div>
          </div>
        </div>

        {/* Words & Signature */}
        <div className="mt-6 pt-4 border-t border-paper-200 flex justify-between items-end gap-8">
          <div className="flex-1 space-y-2">
            <div className="text-xs text-ink-700">
              <span className="text-ink-400 uppercase text-[10px] tracking-wider block">
                Amount in Words
              </span>
              <span className="font-medium">{totals.words}</span>
            </div>
            <div className="text-[10px] text-ink-500 leading-relaxed">
              {profile.terms.slice(0, 3).map((t, i) => (
                <p key={i} className="m-0">
                  &bull; {t}
                </p>
              ))}
            </div>
          </div>
          <div className="text-right shrink-0">
            {profile.signatureDataUrl && (
              // eslint-disable-next-line @next/next/no-img-element
              <img
                src={profile.signatureDataUrl}
                alt="Authorised Signature"
                className="max-h-10 ml-auto mb-1 object-contain"
              />
            )}
            <div className="w-40 border-t border-ink-900 pt-1 text-[10px] font-semibold uppercase tracking-wider text-ink-800">
              {profile.signatoryLabel || 'Authorised Signature'}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
