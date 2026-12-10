import { BusinessProfile, DEFAULT_TERMS, InvoiceRecord, WebAppState } from './types';
import { calculateBillTotals, formatDateDMY, todayISO } from './billingMath';

const STORAGE_KEY = 'mas_billcraft_gst_web_v1';

export function createDefaultProfile(): BusinessProfile {
  return {
    setupComplete: false,
    companyName: '',
    gstNo: '',
    address: '',
    email: '',
    phone: '',
    supportPhone: '',
    supportEmail: '',
    invPrefix: 'INV',
    invYear: String(new Date().getFullYear()),
    nextSeq: 1,
    nonGstPrefix: 'BILL',
    nextNonGstSeq: 1,
    seqPad: 4,
    defaultCurrency: 'INR',
    defaultTax1Label: 'CGST',
    defaultTax1Rate: 9,
    defaultTax2Label: 'SGST',
    defaultTax2Rate: 9,
    useDualTax: true,
    defaultTemplate: 'classic_bordered',
    watermarkDataUrl: '',
    signatureDataUrl: '',
    signatoryLabel: 'Authorised Signature',
    terms: [...DEFAULT_TERMS],
  };
}

export function createSampleProfile(): BusinessProfile {
  return {
    ...createDefaultProfile(),
    setupComplete: true,
    companyName: 'SAMPLE STUDIO INTERIORS',
    gstNo: '07AAAAA0000A1Z5',
    address: 'PLOT 14, INDUSTRIAL ESTATE, NEW DELHI - 110001',
    email: 'billing@example-studio.com',
    phone: '+91 90000 00000',
    supportPhone: '+91 90000 00000',
    supportEmail: 'support@example-studio.com',
    invPrefix: 'MAS',
    invYear: String(new Date().getFullYear()),
    nextSeq: 10,
    seqPad: 4,
  };
}

export function loadWebAppState(): WebAppState {
  const fallback: WebAppState = {
    profile: createDefaultProfile(),
    clients: [],
    bills: [],
  };
  if (typeof window === 'undefined') return fallback;
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return fallback;
    const parsed = JSON.parse(raw) as Partial<WebAppState>;
    const mergedProfile: BusinessProfile = {
      ...createDefaultProfile(),
      ...(parsed.profile ?? {}),
    };
    if (!Array.isArray(mergedProfile.terms) || mergedProfile.terms.length === 0) {
      mergedProfile.terms = [...DEFAULT_TERMS];
    }
    const normalizedBills: InvoiceRecord[] = Array.isArray(parsed.bills)
      ? parsed.bills.map((b) => ({
          ...b,
          isNonGst: Boolean(b.isNonGst),
        }))
      : [];
    return {
      profile: mergedProfile,
      clients: Array.isArray(parsed.clients) ? parsed.clients : [],
      bills: normalizedBills,
    };
  } catch {
    return fallback;
  }
}

export function saveWebAppState(state: WebAppState): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota or private-mode restrictions
  }
}

export function downloadJsonBackup(state: WebAppState): void {
  const payload = JSON.stringify(state, null, 2);
  const blob = new Blob([payload], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `mas_billcraft_backup_${todayISO()}.json`;
  a.click();
  URL.revokeObjectURL(url);
}

export function exportBillsCsv(bills: InvoiceRecord[]): void {
  const headers = [
    'Invoice No',
    'Bill Type',
    'Date',
    'Status',
    'Currency',
    'Client',
    'Client GSTIN',
    'Subtotal',
    'Tax 1',
    'Tax 2',
    'Grand Total',
  ];
  const rows = bills.map((b) => {
    const t = calculateBillTotals(b);
    return [
      b.invoiceNo,
      b.isNonGst ? 'Non-GST' : 'GST',
      formatDateDMY(b.date),
      b.status,
      b.currencyCode,
      b.ref.accountName,
      b.isNonGst ? '' : b.ref.gstNo || '',
      t.subtotal.toFixed(2),
      t.tax1Amount.toFixed(2),
      t.tax2Amount.toFixed(2),
      t.grandTotal.toFixed(2),
    ]
      .map((cell) => `"${String(cell).replace(/"/g, '""')}"`)
      .join(',');
  });
  const csv = [headers.join(','), ...rows].join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `mas_billcraft_invoices_${todayISO()}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}
