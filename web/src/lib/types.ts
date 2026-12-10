export type InvoiceTemplateId = 'classic_bordered' | 'modern_ledger' | 'minimal_executive';

export type InvoiceStatus = 'PENDING' | 'PAID' | 'OVERDUE' | 'VOID';

export interface CurrencyMeta {
  code: string;
  symbol: string;
  name: string;
  majorUnit: string;
  minorUnit: string;
  indianFormat: boolean;
}

export const SUPPORTED_CURRENCIES: CurrencyMeta[] = [
  { code: 'INR', symbol: '₹', name: 'Indian Rupee', majorUnit: 'Rupees', minorUnit: 'Paise', indianFormat: true },
  { code: 'USD', symbol: '$', name: 'US Dollar', majorUnit: 'Dollars', minorUnit: 'Cents', indianFormat: false },
  { code: 'EUR', symbol: '€', name: 'Euro', majorUnit: 'Euros', minorUnit: 'Cents', indianFormat: false },
  { code: 'GBP', symbol: '£', name: 'British Pound', majorUnit: 'Pounds', minorUnit: 'Pence', indianFormat: false },
  { code: 'AED', symbol: 'AED ', name: 'UAE Dirham', majorUnit: 'Dirhams', minorUnit: 'Fils', indianFormat: false },
  { code: 'CAD', symbol: 'CA$', name: 'Canadian Dollar', majorUnit: 'Dollars', minorUnit: 'Cents', indianFormat: false },
  { code: 'AUD', symbol: 'A$', name: 'Australian Dollar', majorUnit: 'Dollars', minorUnit: 'Cents', indianFormat: false },
  { code: 'SGD', symbol: 'S$', name: 'Singapore Dollar', majorUnit: 'Dollars', minorUnit: 'Cents', indianFormat: false },
];

export interface TaxPreset {
  id: string;
  name: string;
  region: string;
  currencyCode: string;
  tax1Label: string;
  tax1Rate: number;
  tax2Label: string;
  tax2Rate: number;
  useDualTax: boolean;
}

export const BUILTIN_TAX_PRESETS: TaxPreset[] = [
  { id: 'in_18', name: 'India GST 18% (CGST 9% + SGST 9%)', region: 'India Local', currencyCode: 'INR', tax1Label: 'CGST', tax1Rate: 9, tax2Label: 'SGST', tax2Rate: 9, useDualTax: true },
  { id: 'in_12', name: 'India GST 12% (CGST 6% + SGST 6%)', region: 'India Local', currencyCode: 'INR', tax1Label: 'CGST', tax1Rate: 6, tax2Label: 'SGST', tax2Rate: 6, useDualTax: true },
  { id: 'in_5', name: 'India GST 5% (CGST 2.5% + SGST 2.5%)', region: 'India Local', currencyCode: 'INR', tax1Label: 'CGST', tax1Rate: 2.5, tax2Label: 'SGST', tax2Rate: 2.5, useDualTax: true },
  { id: 'in_28', name: 'India GST 28% (CGST 14% + SGST 14%)', region: 'India Local', currencyCode: 'INR', tax1Label: 'CGST', tax1Rate: 14, tax2Label: 'SGST', tax2Rate: 14, useDualTax: true },
  { id: 'in_igst_18', name: 'India Interstate IGST 18%', region: 'India Interstate', currencyCode: 'INR', tax1Label: 'IGST', tax1Rate: 18, tax2Label: '', tax2Rate: 0, useDualTax: false },
  { id: 'uae_vat_5', name: 'UAE VAT 5%', region: 'UAE', currencyCode: 'AED', tax1Label: 'VAT', tax1Rate: 5, tax2Label: '', tax2Rate: 0, useDualTax: false },
  { id: 'uk_vat_20', name: 'UK VAT 20%', region: 'United Kingdom', currencyCode: 'GBP', tax1Label: 'VAT', tax1Rate: 20, tax2Label: '', tax2Rate: 0, useDualTax: false },
  { id: 'zero_export', name: 'Zero-Rated Export (0%)', region: 'International', currencyCode: 'USD', tax1Label: 'Tax', tax1Rate: 0, tax2Label: '', tax2Rate: 0, useDualTax: false },
];

export const DEFAULT_TERMS: string[] = [
  'All goods and services are non-returnable and non-refundable.',
  'Payment must be made within 15 days from the invoice date; delay may attract interest as per agreement.',
  'Ownership of materials remains with the company until full payment is received.',
  'Any change or additional work beyond the agreed scope will be charged separately.',
  'All disputes are subject to the exclusive jurisdiction of local courts.',
];

export interface BusinessProfile {
  setupComplete: boolean;
  companyName: string;
  gstNo: string;
  address: string;
  email: string;
  phone: string;
  supportPhone: string;
  supportEmail: string;
  invPrefix: string;
  invYear: string;
  nextSeq: number;
  nonGstPrefix: string;
  nextNonGstSeq: number;
  seqPad: number;
  defaultCurrency: string;
  defaultTax1Label: string;
  defaultTax1Rate: number;
  defaultTax2Label: string;
  defaultTax2Rate: number;
  useDualTax: boolean;
  defaultTemplate: InvoiceTemplateId;
  watermarkDataUrl: string;
  signatureDataUrl: string;
  signatoryLabel: string;
  terms: string[];
}

export interface ClientRef {
  id?: string;
  accountName: string;
  registeredAddress: string;
  pan: string;
  gstNo: string;
  shippingAddress: string;
  phone?: string;
  email?: string;
}

export interface BillLineItem {
  id: string;
  description: string;
  qty: string;
  unitPrice: string;
  amount: string;
  manualAmount?: boolean;
}

export interface InvoiceRecord {
  id: string;
  invoiceNo: string;
  isNonGst: boolean;
  date: string;
  dueDate?: string;
  status: InvoiceStatus;
  currencyCode: string;
  tax1Label: string;
  tax1Rate: number;
  tax2Label: string;
  tax2Rate: number;
  useDualTax: boolean;
  templateId: InvoiceTemplateId;
  ref: ClientRef;
  items: BillLineItem[];
  roundOff: boolean;
  issuedAt: string;
}

export interface DraftBill {
  invoiceNo: string;
  isNonGst: boolean;
  date: string;
  dueDate: string;
  status: InvoiceStatus;
  currencyCode: string;
  tax1Label: string;
  tax1Rate: number;
  tax2Label: string;
  tax2Rate: number;
  useDualTax: boolean;
  templateId: InvoiceTemplateId;
  ref: ClientRef;
  items: BillLineItem[];
  roundOff: boolean;
  viewingHistoryId: string | null;
}

export interface WebAppState {
  profile: BusinessProfile;
  clients: ClientRef[];
  bills: InvoiceRecord[];
}

export const TEMPLATE_OPTIONS: { id: InvoiceTemplateId; label: string; description: string }[] = [
  {
    id: 'classic_bordered',
    label: 'Classic Bordered GST',
    description: 'Exact original bordered A4 GST invoice format (Default)',
  },
  {
    id: 'modern_ledger',
    label: 'Modern Clean Ledger',
    description: 'Matte charcoal header bar with structured two-column client block',
  },
  {
    id: 'minimal_executive',
    label: 'Minimal Executive',
    description: 'Spacious editorial typography with clean hairline rules',
  },
];
