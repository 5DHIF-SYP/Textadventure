import { uiText } from '../content/en.ts'

export interface InventoryView {
  items: { key: string; name: string; amount: number; weightKg: number }[]
  weightKg: number
  capacityKg: number
}

const kilograms = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2, useGrouping: false })

export function formatInventory(inventory: InventoryView): string {
  const items = inventory.items.map(({ name, amount }) =>
    `- ${name.replace(/\s+/g, ' ').trim()} × ${amount}`,
  )
  const rows = [
    uiText.inventory.title,
    ...(items.length > 0 ? items : [uiText.inventory.empty]),
    uiText.inventory.weight(kilograms.format(inventory.weightKg), kilograms.format(inventory.capacityKg)),
  ]
  const width = Math.max(...rows.map((row) => row.length))
  const border = `+-${'-'.repeat(width)}-+`

  return [border, ...rows.map((row) => `| ${row.padEnd(width)} |`), border].join('\n')
}
