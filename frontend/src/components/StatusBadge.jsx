export default function StatusBadge({ status }) {
  const value = status || 'ACTIVE'
  return <span className={`status-badge status-${value.toLowerCase()}`}><i />{value.replaceAll('_', ' ')}</span>
}
