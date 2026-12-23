import { AlertTriangle, CheckCircle2, ShieldAlert, XCircle } from 'lucide-react'
import type { Recommendation } from '../types/api'

interface BadgeProps {
  variant: Recommendation | 'VERIFIED' | 'UNVERIFIED' | 'PASS' | 'NEUTRAL'
  label?: string
}

const Badge = ({ variant, label }: BadgeProps) => {
  if (variant === 'HIRE') {
    return (
      <span className="badge badge-hire">
        <CheckCircle2 size={13} aria-hidden="true" />
        <span>{label ?? 'HIRE'}</span>
      </span>
    )
  }
  if (variant === 'BORDERLINE') {
    return (
      <span className="badge badge-borderline">
        <AlertTriangle size={13} aria-hidden="true" />
        <span>{label ?? 'BORDERLINE'}</span>
      </span>
    )
  }
  if (variant === 'NO_HIRE') {
    return (
      <span className="badge badge-nohire">
        <XCircle size={13} aria-hidden="true" />
        <span>{label ?? 'NO HIRE'}</span>
      </span>
    )
  }
  if (variant === 'VERIFIED' || variant === 'PASS') {
    return (
      <span className="badge badge-hire">
        <CheckCircle2 size={13} aria-hidden="true" />
        <span>{label ?? variant}</span>
      </span>
    )
  }
  if (variant === 'UNVERIFIED') {
    return (
      <span className="badge badge-nohire">
        <ShieldAlert size={13} aria-hidden="true" />
        <span>{label ?? 'UNVERIFIED QUOTE'}</span>
      </span>
    )
  }
  return <span className="badge badge-neutral">{label ?? variant}</span>
}

export default Badge
