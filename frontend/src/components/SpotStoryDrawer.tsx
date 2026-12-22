import { useEffect, useState } from 'react';
import {
  Clock,
  ExternalLink,
  Globe,
  Loader2,
  MapPin,
  Phone,
  Square,
  Star,
  Utensils,
  Volume2,
  X,
} from 'lucide-react';
import { ApiError, getSpotStory } from '../api/client';
import type { Place, SpotStoryResponse } from '../api/schemas';
import {
  formatCuisine,
  formatDistance,
  formatOpeningHoursForDate,
} from '../utils/format';

interface SpotStoryDrawerProps {
  place: Place | null;
  defaultTargetLang: string;
  destination?: string;
  tripDate?: string;
  isPublicHoliday?: boolean;
  onClose: () => void;
}

const STORY_LANGS = ['en', 'de', 'vi', 'fr'] as const;

function isSafeHttpUrl(url?: string | null): boolean {
  if (!url) return false;
  try {
    const parsed = new URL(url);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

export function SpotStoryDrawer({
  place,
  defaultTargetLang,
  destination,
  tripDate,
  isPublicHoliday = false,
  onClose,
}: SpotStoryDrawerProps) {
  const [targetLang, setTargetLang] = useState(defaultTargetLang);
  const [story, setStory] = useState<SpotStoryResponse | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [isSpeaking, setIsSpeaking] = useState(false);

  const hasSpeechApi =
    typeof window !== 'undefined' &&
    'speechSynthesis' in window &&
    Boolean(window.speechSynthesis);

  useEffect(() => {
    setTargetLang(defaultTargetLang);
  }, [defaultTargetLang, place?.id]);

  // Cancel TTS when switching spots, changing language, or unmounting
  useEffect(() => {
    return () => {
      if (typeof window !== 'undefined' && window.speechSynthesis) {
        window.speechSynthesis.cancel();
      }
      setIsSpeaking(false);
    };
  }, [place?.id, targetLang]);

  useEffect(() => {
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape' && place) {
        onClose();
      }
    }
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [place, onClose]);

  useEffect(() => {
    if (!place || place.pageId == null || !place.wikiLang) {
      setStory(null);
      setError(null);
      setIsLoading(false);
      return;
    }

    const controller = new AbortController();
    setIsLoading(true);
    setError(null);

    getSpotStory(
      {
        pageId: place.pageId,
        wikiLang: place.wikiLang,
        targetLang,
        placeName: place.name,
      },
      controller.signal,
    )
      .then((res) => {
        if (!controller.signal.aborted) {
          setStory(res);
          setIsLoading(false);
        }
      })
      .catch((err) => {
        if (controller.signal.aborted) return;
        setStory(null);
        setIsLoading(false);
        if (err instanceof ApiError) {
          setError(`${err.message} (Correlation ID: ${err.correlationId})`);
        } else {
          setError('Unable to load the grounded Spot Story right now.');
        }
      });

    return () => {
      controller.abort();
    };
  }, [place, targetLang]);

  if (!place) {
    return null;
  }

  const isWikipediaPlace = place.pageId != null && Boolean(place.wikiLang);
  const heroImage = story?.thumbnailUrl ?? place.thumbnailUrl ?? null;
  const sourceUrl = story?.sourceUrl ?? place.sourceUrl ?? null;
  const cleanCuisine = formatCuisine(place.cuisine, 4);
  const dayHours = formatOpeningHoursForDate(
    place.openingHours,
    tripDate,
    isPublicHoliday,
  );
  const headerBadge =
    place.category === 'MUSEUM'
      ? 'Museum Details'
      : place.category === 'SIGHT'
        ? 'Landmark Details'
        : 'Dining Details';
  const googleMapsUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(
    [place.name, destination?.trim() || place.address].filter(Boolean).join(', '),
  )}`;

  function handleSpeak() {
    if (!hasSpeechApi || !story) return;
    if (isSpeaking) {
      window.speechSynthesis.cancel();
      setIsSpeaking(false);
      return;
    }
    window.speechSynthesis.cancel();
    const text = [
      story.title,
      story.whyFamous,
      ...story.historyHighlights,
      story.visitorTip ?? '',
    ]
      .filter(Boolean)
      .join('. ');
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = targetLang;
    utterance.onend = () => setIsSpeaking(false);
    utterance.onerror = () => setIsSpeaking(false);
    setIsSpeaking(true);
    window.speechSynthesis.speak(utterance);
  }

  return (
    <div className="fixed inset-0 z-50 flex justify-end">
      <div
        aria-hidden="true"
        onClick={onClose}
        className="fixed inset-0 cursor-pointer bg-[#1C1917]/40 backdrop-blur-[1px]"
      />

      <aside
        role="dialog"
        aria-modal="true"
        aria-labelledby="spot-drawer-title"
        className="relative z-10 flex h-full w-full max-w-md flex-col overflow-y-auto border-l border-[#E5DFD3] bg-white p-5 shadow-2xl"
      >
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2
              id="spot-drawer-title"
              className="font-display text-2xl font-bold leading-tight text-[#1C1917]"
            >
              {place.name}
            </h2>
            <p className="mt-1 text-xs font-medium text-[#0F766E]">{headerBadge}</p>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="shrink-0 cursor-pointer rounded-lg border border-[#E5DFD3] p-1.5 text-[#57534E] transition-colors hover:bg-[#FAF8F4] hover:text-[#1C1917] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2 text-xs text-[#57534E]">
          <span className="rounded-md bg-[#FAF8F4] px-2 py-0.5 font-medium text-[#1C1917] ring-1 ring-[#E5DFD3]">
            {place.category}
          </span>
          <span className="inline-flex items-center gap-1 tabular-nums">
            <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
            {formatDistance(place.distanceMeters)}
          </span>
          {place.rating != null && (
            <span className="inline-flex items-center gap-1 font-semibold text-[#92400E] tabular-nums">
              <Star className="h-3.5 w-3.5 fill-[#B45309] text-[#B45309]" aria-hidden="true" />
              {place.rating.toFixed(1)}
              {place.reviewCount != null ? ` (${place.reviewCount})` : ''}
            </span>
          )}
          {place.priceLevel && <span>{place.priceLevel}</span>}
        </div>

        {heroImage && (
          <img
            src={heroImage}
            alt={place.name}
            className="mt-4 h-48 w-full rounded-xl border border-[#E5DFD3] object-cover"
          />
        )}

        {(cleanCuisine || dayHours || place.openingHours) && (
          <div className="mt-4 space-y-2 rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3 text-xs text-[#57534E]">
            <div className="flex flex-wrap items-center gap-3">
              {cleanCuisine && (
                <span className="inline-flex items-center gap-1.5 font-medium text-[#1C1917]">
                  <Utensils className="h-3.5 w-3.5 text-[#B45309]" aria-hidden="true" />
                  {cleanCuisine}
                </span>
              )}
              {dayHours && (
                <span
                  className={
                    dayHours.isClosed
                      ? 'inline-flex items-center gap-1.5 rounded-full bg-[#FFFBEB] px-2 py-0.5 font-medium text-[#92400E] ring-1 ring-[#F59E0B]/40'
                      : 'inline-flex items-center gap-1.5 font-medium text-[#1C1917] tabular-nums'
                  }
                >
                  <Clock className="h-3.5 w-3.5 text-[#0F766E]" aria-hidden="true" />
                  {dayHours.label}
                </span>
              )}
            </div>
            {place.openingHours && (
              <div className="text-[11px] text-[#57534E]">
                <span className="font-semibold text-[#1C1917]">Weekly hours: </span>
                {place.openingHours}
              </div>
            )}
          </div>
        )}

        {((place.dietaryOptions && place.dietaryOptions.length > 0) ||
          (place.facilities && place.facilities.length > 0)) && (
          <div className="mt-3 flex flex-wrap gap-1.5">
            {place.dietaryOptions?.map((opt) => (
              <span
                key={`diet-${opt}`}
                className="rounded-full bg-[#ECFDF5] px-2.5 py-0.5 text-xs font-medium text-[#047857] ring-1 ring-[#10B981]/30"
              >
                {opt}
              </span>
            ))}
            {place.facilities?.map((fac) => (
              <span
                key={`fac-${fac}`}
                className="rounded-full bg-[#F3EFE7] px-2.5 py-0.5 text-xs font-medium text-[#1C1917]"
              >
                {fac}
              </span>
            ))}
          </div>
        )}

        {isWikipediaPlace ? (
          <div className="mt-4 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#E5DFD3] pb-3">
              <div className="flex flex-wrap gap-1 rounded-lg border border-[#E5DFD3] bg-[#F3EFE7] p-0.5" role="group" aria-label="Story language">
                {STORY_LANGS.map((lang) => {
                  const active = targetLang === lang;
                  return (
                    <button
                      key={lang}
                      type="button"
                      aria-pressed={active}
                      className={`shrink-0 cursor-pointer whitespace-nowrap rounded-md px-2.5 py-1 text-xs font-semibold uppercase transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 ${
                        active
                          ? 'bg-[#0F766E] text-white'
                          : 'text-[#57534E] hover:text-[#1C1917]'
                      }`}
                      onClick={() => setTargetLang(lang)}
                    >
                      {lang.toUpperCase()}
                    </button>
                  );
                })}
              </div>

              <button
                type="button"
                onClick={handleSpeak}
                disabled={!hasSpeechApi || !story}
                title={
                  hasSpeechApi
                    ? 'Read Spot Story aloud'
                    : 'Text-to-speech is not supported in this browser'
                }
                className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-lg border border-[#D6CFC2] bg-white px-2.5 py-1 text-xs font-medium text-[#1C1917] transition-colors hover:border-[#C2410C] hover:text-[#C2410C] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#C2410C]/40 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {isSpeaking ? (
                  <>
                    <Square className="h-3.5 w-3.5" aria-hidden="true" />
                    Stop
                  </>
                ) : (
                  <>
                    <Volume2 className="h-3.5 w-3.5" aria-hidden="true" />
                    Listen
                  </>
                )}
              </button>
            </div>

            {isLoading && (
              <div className="flex items-center gap-2 py-6 text-sm text-[#57534E]">
                <Loader2 className="h-4 w-4 animate-spin text-[#C2410C]" aria-hidden="true" />
                Loading grounded Wikipedia story...
              </div>
            )}

            {error && (
              <p
                role="alert"
                className="rounded-xl border border-[#FCA5A5] bg-[#FEF2F2] p-3 text-xs text-[#991B1B]"
              >
                {error}
              </p>
            )}

            {story && !isLoading && (
              <div className="space-y-4 text-sm leading-relaxed text-[#1C1917]">
                <div>
                  <h3 className="text-xs font-semibold text-[#1C1917]">
                    Why It&apos;s Famous
                  </h3>
                  <p className="mt-1 text-[#57534E]">{story.whyFamous}</p>
                </div>

                {story.historyHighlights.length > 0 && (
                  <div>
                    <h3 className="text-xs font-semibold text-[#1C1917]">
                      History Highlights
                    </h3>
                    <ul className="mt-1.5 space-y-1.5 text-xs text-[#57534E]">
                      {story.historyHighlights.map((item, idx) => (
                        <li key={idx} className="flex gap-2">
                          <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-[#C2410C]" />
                          <span>{item}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                {story.visitorTip && (
                  <div className="rounded-xl border border-[#F59E0B]/40 bg-[#FFFBEB] p-3 text-xs text-[#78350F]">
                    <span className="font-semibold">Visitor Tip: </span>
                    {story.visitorTip}
                  </div>
                )}

                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[#E5DFD3] pt-3 text-xs text-[#57534E]">
                  <span>
                    Grounded in <span className="font-mono text-[#1C1917]">{story.groundedSource}</span>
                  </span>
                  {sourceUrl && (
                    <a
                      href={sourceUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 font-medium text-[#0F766E] underline-offset-2 hover:underline"
                    >
                      Wikipedia
                      <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                    </a>
                  )}
                </div>
              </div>
            )}
          </div>
        ) : (
          <div className="mt-4 space-y-3 text-xs text-[#57534E]">
            {place.summary && <p className="text-sm leading-relaxed text-[#1C1917]">{place.summary}</p>}

            {(place.address || place.phone || isSafeHttpUrl(place.sourceUrl)) && (
              <div className="space-y-2 rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-3">
                {place.address && (
                  <div className="flex items-start gap-2">
                    <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-[#0F766E]" aria-hidden="true" />
                    <span className="text-[#1C1917]">{place.address}</span>
                  </div>
                )}
                {place.phone && (
                  <div className="flex items-center gap-2">
                    <Phone className="h-3.5 w-3.5 shrink-0 text-[#0F766E]" aria-hidden="true" />
                    <a
                      href={`tel:${place.phone}`}
                      className="font-medium text-[#0F766E] underline-offset-2 hover:underline"
                    >
                      {place.phone}
                    </a>
                  </div>
                )}
                {isSafeHttpUrl(place.sourceUrl) && (
                  <div className="flex items-center gap-2">
                    <Globe className="h-3.5 w-3.5 shrink-0 text-[#0F766E]" aria-hidden="true" />
                    <a
                      href={place.sourceUrl!}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 font-medium text-[#0F766E] underline-offset-2 hover:underline"
                    >
                      Official Website
                      <ExternalLink className="h-3 w-3" aria-hidden="true" />
                    </a>
                  </div>
                )}
              </div>
            )}

            <a
              href={googleMapsUrl}
              target="_blank"
              rel="noreferrer"
              className="inline-flex w-full items-center justify-center gap-1.5 rounded-xl border border-[#0F766E] bg-white px-3 py-2 text-xs font-semibold text-[#0F766E] transition-colors hover:bg-[#F0FDFA] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#0F766E]/40"
            >
              Check Reviews on Google Maps
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
          </div>
        )}

        {place.reviewSnippets && place.reviewSnippets.length > 0 && (
          <div className="mt-5 border-t border-[#E5DFD3] pt-4">
            <h3 className="text-xs font-semibold text-[#1C1917]">Visitor Highlights</h3>
            <ul className="mt-2 space-y-2 text-xs text-[#57534E]">
              {place.reviewSnippets.map((snippet, idx) => (
                <li
                  key={idx}
                  className="rounded-xl border border-[#E5DFD3] bg-[#FAF8F4] p-2.5 italic"
                >
                  &ldquo;{snippet}&rdquo;
                </li>
              ))}
            </ul>
          </div>
        )}
      </aside>
    </div>
  );
}
