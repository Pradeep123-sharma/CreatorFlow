export function Container({ children, className = '', size = 'default' }) {
  const maxWidth =
    size === 'narrow'
      ? 'max-w-4xl'
      : size === 'wide'
        ? 'max-w-7xl'
        : 'max-w-6xl'

  return (
    <div className={`${maxWidth} mx-auto px-4 sm:px-6 lg:px-8 ${className}`}>
      {children}
    </div>
  )
}
