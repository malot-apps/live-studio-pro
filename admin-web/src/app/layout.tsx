import type { Metadata } from 'next';
import './globals.css';

export const metadata: Metadata = {
  title: 'Live Studio Pro — Admin Command Center',
  description: 'Remote configuration, analytics, updates, ads, and support dashboard for Live Studio Pro.',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" className="dark">
      <body className="min-h-screen antialiased">{children}</body>
    </html>
  );
}
