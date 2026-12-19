import {
  BusinessProfile,
  ClientRef,
  CurrencyMeta,
  DraftBill,
  InvoiceRecord,
  SUPPORTED_CURRENCIES,
} from './types';

export interface FormattedClientBlock {
  accountName: string;
  registeredAddress: string;
  distinctShippingAddress: string | null;
  pan: string;
  gstNo: string;
}

const ACCOUNT_LABEL_RE =
  /^(?:ref\s*to|account\s*name|client\s*name|billed\s*to|bill\s*to|customer\s*name)\s*[:\-–—]+\s*/i;
const REG_LABEL_RE =
  /^(?:registered\s*address|reg\.?\s*address|billing\s*address|address)\s*[:\-–—]+\s*/i;
const SHIP_LABEL_RE =
  /^(?:shipping\s*address|ship\s*to|delivery\s*address|address)\s*[:\-–—]+\s*/i;
const PAN_LABEL_RE = /^(?:pan\s*(?:no\.?)?)\s*[:\-–—]+\s*/i;
const GST_LABEL_RE = /^(?:g\.?s\.?t\.?\s*(?:in|no\.?)?)\s*[:\-–—]+\s*/i;

function collapseSpaces(val: string): string {
  return val.trim().replace(/[ \t\u00A0]+/g, ' ');
}

function stripLeadingLabels(raw: string, regex: RegExp): string {
  let current = collapseSpaces(raw);
  for (let i = 0; i < 2; i += 1) {
    const next = current.replace(regex, '').trim();
    if (next === current) break;
    current = next;
  }
  return current;
}

function normalizeForCompare(val: string): string {
  return val.toLowerCase().replace(/[\p{P}\p{Z}\s]+/gu, '');
}

function escapeRegExp(val: string): string {
  return val.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function cleanAddress(raw: string, labelRegex: RegExp, clientName: string): string {
  if (!raw || !raw.trim()) return '';
  let lines = raw
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n')
    .split('\n')
    .map((line) => collapseSpaces(line))
    .filter(Boolean);

  if (lines.length === 0) return '';

  const firstCleaned = stripLeadingLabels(lines[0], labelRegex);
  lines = firstCleaned ? [firstCleaned, ...lines.slice(1)] : lines.slice(1);
  if (lines.length === 0) return '';

  if (clientName) {
    const normClient = normalizeForCompare(clientName);
    const bareFirst = lines[0].replace(/[,;\-–—:]+$/g, '').trim();
    if (normalizeForCompare(bareFirst) === normClient) {
      lines = lines.slice(1);
    } else {
      const prefixRe = new RegExp(`^${escapeRegExp(clientName)}\\s*[,;:\\-–—]+\\s*`, 'i');
      const stripped = lines[0].replace(prefixRe, '').trim();
      if (stripped !== lines[0]) {
        lines = stripped ? [stripped, ...lines.slice(1)] : lines.slice(1);
      }
    }
  }

  if (lines.length === 0) return '';
  const afterName = stripLeadingLabels(lines[0], labelRegex);
  lines = afterName ? [afterName, ...lines.slice(1)] : lines.slice(1);
  if (lines.length === 0) return '';

  const cleaned = lines
    .map((line, idx) => (idx < lines.length - 1 ? line.replace(/,+$/g, '').trim() : line.trim()))
    .filter(Boolean);
  return collapseSpaces(cleaned.join(', '));
}

export function formatClientBlock(
  ref: Pick<ClientRef, 'accountName' | 'registeredAddress' | 'shippingAddress' | 'pan' | 'gstNo'>
): FormattedClientBlock {
  const accountName = stripLeadingLabels(ref.accountName || '', ACCOUNT_LABEL_RE);
  const registeredAddress = cleanAddress(ref.registeredAddress || '', REG_LABEL_RE, accountName);
  const cleanedShipping = cleanAddress(ref.shippingAddress || '', SHIP_LABEL_RE, accountName);
  const regNorm = normalizeForCompare(registeredAddress);
  const shipNorm = normalizeForCompare(cleanedShipping);
  const distinctShippingAddress =
    cleanedShipping && (!regNorm || shipNorm !== regNorm) ? cleanedShipping : null;

  return {
    accountName,
    registeredAddress,
    distinctShippingAddress,
    pan: stripLeadingLabels(ref.pan || '', PAN_LABEL_RE).toUpperCase(),
    gstNo: stripLeadingLabels(ref.gstNo || '', GST_LABEL_RE).toUpperCase(),
  };
}

export function getCurrencyMeta(code: string): CurrencyMeta {
  return (
    SUPPORTED_CURRENCIES.find((c) => c.code.toUpperCase() === (code || 'INR').toUpperCase()) ??
    SUPPORTED_CURRENCIES[0]
  );
}

export function todayISO(): string {
  const d = new Date();
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
}

export function addDaysISO(baseIso: string, days: number): string {
  const d = baseIso ? new Date(`${baseIso}T00:00:00`) : new Date();
  if (Number.isNaN(d.getTime())) return todayISO();
  d.setDate(d.getDate() + days);
  const yyyy = d.getFullYear();
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
}

export function formatDateDMY(iso: string): string {
  if (!iso) return '—';
  const parts = iso.split('-');
  if (parts.length !== 3) return iso;
  return `${parts[2]}-${parts[1]}-${parts[0]}`;
}

export function formatMoney(amount: number, currencyCode = 'INR', decimals = 2): string {
  const meta = getCurrencyMeta(currencyCode);
  const n = Number(amount);
  const safe = Number.isFinite(n) ? n : 0;
  const formatted = safe.toLocaleString(meta.indianFormat ? 'en-IN' : 'en-US', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
  return `${meta.symbol}${meta.symbol.endsWith(' ') ? '' : ' '}${formatted}`;
}

export function formatNumber(amount: number, currencyCode = 'INR', decimals = 2): string {
  const meta = getCurrencyMeta(currencyCode);
  const n = Number(amount);
  const safe = Number.isFinite(n) ? n : 0;
  return safe.toLocaleString(meta.indianFormat ? 'en-IN' : 'en-US', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
}

export function formatCompact(value: string | number): string {
  const n = Number(value);
  if (!Number.isFinite(n)) return '0';
  const isWhole = Math.abs(n - Math.round(n)) < 0.0001;
  return isWhole ? String(Math.round(n)) : n.toFixed(2);
}

export function formatRate(rate: number): string {
  const isWhole = Math.abs(rate - Math.round(rate)) < 0.0001;
  return isWhole ? `${Math.round(rate)}%` : `${rate.toFixed(2)}%`;
}

export function amountToWords(amount: number, currencyCode = 'INR'): string {
  const meta = getCurrencyMeta(currencyCode);
  const num = Number(amount);
  if (!Number.isFinite(num) || num < 0) return 'Zero Only';

  const rounded = Math.round(num * 100) / 100;
  const whole = Math.floor(rounded);
  const frac = Math.round((rounded - whole) * 100);

  const ones = [
    '', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine',
    'Ten', 'Eleven', 'Twelve', 'Thirteen', 'Fourteen', 'Fifteen', 'Sixteen',
    'Seventeen', 'Eighteen', 'Nineteen',
  ];
  const tens = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety'];

  const twoDigits = (n: number): string => {
    if (n === 0) return '';
    if (n < 20) return ones[n];
    const t = Math.floor(n / 10);
    const o = n % 10;
    return o > 0 ? `${tens[t]}-${ones[o]}` : tens[t];
  };

  const threeDigits = (n: number): string => {
    const h = Math.floor(n / 100);
    const r = n % 100;
    const parts: string[] = [];
    if (h > 0) parts.push(`${ones[h]} Hundred`);
    if (r > 0) parts.push(twoDigits(r));
    return parts.join(' ');
  };

  const convertIndian = (n: number): string => {
    if (n === 0) return 'Zero';
    const parts: string[] = [];
    const crore = Math.floor(n / 10000000);
    n %= 10000000;
    const lakh = Math.floor(n / 100000);
    n %= 100000;
    const thousand = Math.floor(n / 1000);
    n %= 1000;
    if (crore > 0) parts.push(`${convertIndian(crore)} Crore`);
    if (lakh > 0) parts.push(`${twoDigits(lakh)} Lakh`);
    if (thousand > 0) parts.push(`${twoDigits(thousand)} Thousand`);
    if (n > 0) parts.push(threeDigits(n));
    return parts.join(' ');
  };

  const convertInternational = (n: number): string => {
    if (n === 0) return 'Zero';
    const scales = ['', 'Thousand', 'Million', 'Billion'];
    const parts: string[] = [];
    let scaleIdx = 0;
    let remaining = n;
    while (remaining > 0 && scaleIdx < scales.length) {
      const chunk = remaining % 1000;
      if (chunk > 0) {
        const label = scales[scaleIdx] ? `${threeDigits(chunk)} ${scales[scaleIdx]}` : threeDigits(chunk);
        parts.unshift(label);
      }
      remaining = Math.floor(remaining / 1000);
      scaleIdx += 1;
    }
    return parts.join(' ');
  };

  const wholeWords = meta.indianFormat ? convertIndian(whole) : convertInternational(whole);
  if (meta.code === 'INR') {
    const base = `Rupees ${wholeWords}`;
    return frac > 0 ? `${base} and ${twoDigits(frac)} Paise Only` : `${base} Only`;
  }
  const base = `${wholeWords} ${meta.majorUnit}`;
  return frac > 0 ? `${base} and ${twoDigits(frac)} ${meta.minorUnit} Only` : `${base} Only`;
}

export interface CalculatedTotals {
  subtotal: number;
  tax1Amount: number;
  tax2Amount: number;
  rawGrand: number;
  grandTotal: number;
  roundDiff: number;
  words: string;
}

export function calculateBillTotals(
  bill: Pick<
    DraftBill | InvoiceRecord,
    'items' | 'tax1Rate' | 'tax2Rate' | 'useDualTax' | 'roundOff' | 'currencyCode'
  > & { isNonGst?: boolean }
): CalculatedTotals {
  let subtotal = 0;
  for (const item of bill.items) {
    const val = parseFloat(item.amount);
    if (Number.isFinite(val) && val > 0) {
      subtotal += val;
    }
  }
  subtotal = Math.round(subtotal * 100) / 100;
  const r1 = bill.isNonGst ? 0 : Math.max(0, Math.min(100, Number(bill.tax1Rate) || 0));
  const r2 =
    bill.isNonGst || !bill.useDualTax ? 0 : Math.max(0, Math.min(100, Number(bill.tax2Rate) || 0));

  const tax1Amount = Math.round(subtotal * (r1 / 100) * 100) / 100;
  const tax2Amount = Math.round(subtotal * (r2 / 100) * 100) / 100;
  const rawGrand = Math.round((subtotal + tax1Amount + tax2Amount) * 100) / 100;
  const grandTotal = bill.roundOff ? Math.round(rawGrand) : rawGrand;
  const roundDiff = Math.round((grandTotal - rawGrand) * 100) / 100;

  return {
    subtotal,
    tax1Amount,
    tax2Amount,
    rawGrand,
    grandTotal,
    roundDiff,
    words: amountToWords(grandTotal, bill.currencyCode),
  };
}

export function buildInvoiceNumber(
  profile: Pick<BusinessProfile, 'invPrefix' | 'invYear' | 'nextSeq' | 'seqPad'>
): string {
  const prefix = (profile.invPrefix || 'INV').trim().toUpperCase();
  const year = (profile.invYear || String(new Date().getFullYear())).trim();
  const pad = Math.max(2, Math.min(6, Number(profile.seqPad) || 4));
  const seq = Math.max(1, parseInt(String(profile.nextSeq), 10) || 1);
  const padded = String(seq).padStart(pad, '0');
  return year ? `${prefix}-${year}-${padded}` : `${prefix}-${padded}`;
}

export function buildNonGstNumber(
  profile: Pick<BusinessProfile, 'nonGstPrefix' | 'nextNonGstSeq' | 'seqPad'>
): string {
  const prefix = (profile.nonGstPrefix || 'BILL').trim().toUpperCase();
  const pad = Math.max(2, Math.min(6, Number(profile.seqPad) || 4));
  const seq = Math.max(1, parseInt(String(profile.nextNonGstSeq), 10) || 1);
  const padded = String(seq).padStart(pad, '0');
  return `${prefix}-${padded}`;
}

export function buildBillNumber(profile: BusinessProfile, isNonGst = false): string {
  return isNonGst ? buildNonGstNumber(profile) : buildInvoiceNumber(profile);
}

export function isLatestBillInSeries(
  bill: Pick<InvoiceRecord, 'invoiceNo' | 'isNonGst'>,
  profile: BusinessProfile
): boolean {
  if (bill.isNonGst) {
    const nextSeq = Math.max(1, parseInt(String(profile.nextNonGstSeq), 10) || 1);
    if (nextSeq <= 1) return false;
    const latestIssued = buildNonGstNumber({ ...profile, nextNonGstSeq: nextSeq - 1 });
    return bill.invoiceNo.trim().toUpperCase() === latestIssued.toUpperCase();
  }
  const nextSeq = Math.max(1, parseInt(String(profile.nextSeq), 10) || 1);
  if (nextSeq <= 1) return false;
  const latestIssued = buildInvoiceNumber({ ...profile, nextSeq: nextSeq - 1 });
  return bill.invoiceNo.trim().toUpperCase() === latestIssued.toUpperCase();
}

export function validateGstin(value: string): string | null {
  const trimmed = value.trim().toUpperCase();
  if (!trimmed) return null;
  if (!/^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/.test(trimmed)) {
    return 'GSTIN must be 15 valid alphanumeric characters (e.g., 27AAAAA0000A1Z5)';
  }
  return null;
}

export function validatePan(value: string): string | null {
  const trimmed = value.trim().toUpperCase();
  if (!trimmed) return null;
  if (!/^[A-Z]{5}[0-9]{4}[A-Z]{1}$/.test(trimmed)) {
    return 'PAN must be 10 characters (e.g., AAAAA0000A)';
  }
  return null;
}

export function createEmptyDraft(profile: BusinessProfile, isNonGst = false): DraftBill {
  const issueDate = todayISO();
  return {
    invoiceNo: buildBillNumber(profile, isNonGst),
    isNonGst,
    date: issueDate,
    dueDate: addDaysISO(issueDate, 15),
    status: 'PENDING',
    currencyCode: profile.defaultCurrency || 'INR',
    tax1Label: profile.defaultTax1Label || 'CGST',
    tax1Rate: profile.defaultTax1Rate ?? 9,
    tax2Label: profile.useDualTax ? (profile.defaultTax2Label || 'SGST') : '',
    tax2Rate: profile.useDualTax ? (profile.defaultTax2Rate ?? 9) : 0,
    useDualTax: profile.useDualTax ?? true,
    templateId: profile.defaultTemplate || 'classic_bordered',
    ref: {
      accountName: '',
      registeredAddress: '',
      pan: '',
      gstNo: '',
      shippingAddress: '',
      phone: '',
      email: '',
    },
    items: [
      { id: `item_${Date.now()}`, description: '', qty: '1', unitPrice: '', amount: '', manualAmount: false },
    ],
    roundOff: false,
    viewingHistoryId: null,
  };
}
