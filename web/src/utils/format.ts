const kes = new Intl.NumberFormat('en-KE', {
  style: 'currency',
  currency: 'KES',
  currencyDisplay: 'code',
})

const dateTime = new Intl.DateTimeFormat('en-KE', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

/** `185000` → `KES 185,000.00`. `currencyDisplay: 'code'` because en-KE's symbol is "Ksh". */
export function formatKes(amount: number): string {
  return kes.format(amount)
}

/** ISO instant → `30 Nov 2026, 09:15` in the viewer's time zone. */
export function formatDateTime(iso: string): string {
  return dateTime.format(new Date(iso))
}
