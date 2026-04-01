import type { Metadata } from "next";
import { Inter, Poppins } from "next/font/google";
import "./globals.css";
import { FloatingButtonProvider } from "@/components/ui/floating-button-provider";
import { AgentationProvider } from "@/components/dev/AgentationProvider";
import { AppShell } from "@/components/app-sidebar";

const inter = Inter({
  subsets: ["latin"],
  variable: "--font-inter",
});

const poppins = Poppins({
  subsets: ["latin"],
  weight: ["400", "500", "600", "700"],
  variable: "--font-poppins",
});

export const metadata: Metadata = {
  title: "Xeni Prototype",
  description: "Immigration case management application",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body className={`${inter.variable} ${poppins.variable} font-sans antialiased`}>
        <FloatingButtonProvider>
          <AppShell>
            {children}
          </AppShell>
          <AgentationProvider />
        </FloatingButtonProvider>
      </body>
    </html>
  );
}
