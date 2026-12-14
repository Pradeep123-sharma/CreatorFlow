export function getMonthlyUsage(summary) {
  if (!summary) return null
  return {
    currentMonth: summary.currentMonth,
    monthlyDmCount: summary.monthlyDmCount,
    monthlyDmUsageByAccount: summary.monthlyDmUsageByAccount || [],
  }
}
