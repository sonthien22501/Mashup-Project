import { AlertTriangle } from 'lucide-react';
import type { ServiceStatus, ServiceWarning } from '../api/schemas';

interface PartialWarningBannerProps {
  status: ServiceStatus;
  warnings: ServiceWarning[];
}

export function PartialWarningBanner({ status, warnings }: PartialWarningBannerProps) {
  if (status === 'COMPLETE' && warnings.length === 0) {
    return null;
  }

  return (
    <section
      role="status"
      aria-label="Partial plan warnings"
      className="rounded-xl border border-[#F59E0B] bg-[#FFFBEB] p-4 text-[#92400E]"
    >
      <div className="flex items-start gap-2.5">
        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-[#B45309]" aria-hidden="true" />
        <div className="min-w-0 flex-1">
          <h2 className="text-sm font-semibold text-[#78350F]">
            {status === 'PARTIAL' ? 'Partial Plan — Degraded Upstream Data' : 'Service Notices'}
          </h2>
          {warnings.length > 0 && (
            <ul className="mt-2 space-y-1.5 text-xs">
              {warnings.map((w, idx) => (
                <li
                  key={`${w.service}-${w.code}-${idx}`}
                  className="flex flex-wrap items-center gap-x-2 gap-y-1"
                >
                  <span className="rounded bg-[#FEF3C7] px-1.5 py-0.5 font-mono font-medium text-[#78350F]">
                    {w.service}
                  </span>
                  <span className="rounded border border-[#FCD34D] px-1.5 py-0.5 font-mono text-[#92400E]">
                    {w.code}
                  </span>
                  <span className="text-[#78350F]">{w.message}</span>
                  {w.fallbackUsed && (
                    <span className="rounded bg-white px-1.5 py-0.5 font-medium text-[#92400E] ring-1 ring-[#F59E0B]/30">
                      Fallback active
                    </span>
                  )}
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </section>
  );
}
