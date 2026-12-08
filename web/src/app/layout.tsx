import type { Metadata } from 'next';
import { Inter, JetBrains_Mono } from 'next/font/google';
import './globals.css';

const inter = Inter({
  subsets: ['latin'],
  variable: '--font-inter',
  display: 'swap',
});

const jetbrainsMono = JetBrains_Mono({
  subsets: ['latin'],
  variable: '--font-mono',
  display: 'swap',
});

export const metadata: Metadata = {
  title: 'MAS BillCraft GST — Web Billing & Tax Invoice Generator',
  description:
    'Local-first GST Tax Invoice & Bill Generator for desktop and mobile browsers. Preserves the classic bordered A4 GST invoice format with optional Modern Clean Ledger and Minimal Executive templates.',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className={`${inter.variable} ${jetbrainsMono.variable}`}>
      <body className="min-h-screen bg-paper-100 text-ink-950 font-sans antialiased">
        {children}
      </body>
    </html>
  );
}
