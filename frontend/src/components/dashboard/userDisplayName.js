export function getUserDisplayName(user, fallback) {
  return user?.fullName?.trim() || user?.name?.trim() || user?.email || fallback
}
