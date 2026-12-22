import { useEffect, useState } from 'react';
import {
  Clock,
  ExternalLink,
  Loader2,
  MapPin,
  Square,
  Star,
  Utensils,
  Volume2,
  X,
} from 'lucide-react';
import { ApiError, getSpotStory } from '../api/client';
import type { Place, SpotStoryResponse } from '../api/schemas';
import { formatDistance } from '../utils/format';

interface SpotStoryDrawerProps {
  place: Place | null;
  defaultTargetLang: string;
  onClose: () => void;
}

const STORY_LANGS = ['en', 'de', 'vi', 'fr'] as const;

export function SpotStoryDrawer({
  place,
  defaultTargetLang,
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
      <button
        type="button"
        aria-label="Close spot story drawer"
        onClick={onClose}
        className="fixed inset-0 cursor-pointer bg-[#0F172A]/40"
      />

      <aside
        role="dialog"
        aria-modal="true"
        aria-labelledby="spot-drawer-title"
        className="relative z-10 flex h-full w-full max-w-md flex-col overflow-y-auto border-l border-[#E2E8F0] bg-white p-5 shadow-2xl"
      >
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <span className="inline-block rounded-full bg-[#F1F5F9] px-2.5 py-0.5 text-xs font-medium text-[#0E7490]">
              {isWikipediaPlace ? 'Spot Story' : 'Local Place Details'}
            </span>
            <h2
              id="spot-drawer-title"
              className="mt-1.5 font-serif text-xl font-bold text-[#0F172A]"
            >
              {place.name}
            </h2>
          </div>

          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="shrink-0 cursor-pointer rounded-lg border border-[#E2E8F0] p-1.5 text-[#475569] transition-colors hover:bg-[#F1F5F9] hover:text-[#0F172A]"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2 text-xs text-[#475569]">
          <span className="rounded bg-[#FAFAF8] px-2 py-0.5 font-medium text-[#0F172A] ring-1 ring-[#E2E8F0]">
            {place.category}
          </span>
          <span className="inline-flex items-center gap-1">
            <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
            {formatDistance(place.distanceMeters)}
          </span>
          {place.rating != null && (
            <span className="inline-flex items-center gap-1 font-semibold text-[#B45309]">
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
            className="mt-4 h-48 w-full rounded-lg border border-[#E2E8F0] object-cover"
          />
        )}

        {(place.cuisine || place.openingHours) && (
          <div className="mt-4 flex flex-wrap gap-3 rounded-lg bg-[#FAFAF8] p-3 text-xs text-[#334155]">
            {place.cuisine && (
              <span className="inline-flex items-center gap-1.5">
                <Utensils className="h-3.5 w-3.5 text-[#B45309]" aria-hidden="true" />
                {place.cuisine}
              </span>
            )}
            {place.openingHours && (
              <span className="inline-flex items-center gap-1.5">
                <Clock className="h-3.5 w-3.5 text-[#0E7490]" aria-hidden="true" />
                {place.openingHours}
              </span>
            )}
          </div>
        )}

        {isWikipediaPlace ? (
          <div className="mt-4 space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#E2E8F0] pb-3">
              <div className="flex flex-wrap gap-1.5" role="group" aria-label="Story language">
                {STORY_LANGS.map((lang) => {
                  const active = targetLang === lang;
                  return (
                    <button
                      key={lang}
                      type="button"
                      aria-pressed={active}
                      onClick={() => setTargetLang(lang)}
                      className={`shrink-0 cursor-pointer whitespace-nowrap rounded-md px-2.5 py-1 text-xs font-semibold uppercase transition-colors ${
                        active
                          ? 'bg-[#0E7490] text-white'
                          : 'bg-[#F1F5F9] text-[#334155] hover:bg-[#E2E8F0]'
                      }`}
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
                className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-md border border-[#CBD5E1] bg-white px-2.5 py-1 text-xs font-medium text-[#0F172A] transition-colors hover:border-[#C2410C] hover:text-[#C2410C] disabled:cursor-not-allowed disabled:opacity-50"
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
              <div className="flex items-center gap-2 py-6 text-sm text-[#475569]">
                <Loader2 className="h-4 w-4 animate-spin text-[#C2410C]" aria-hidden="true" />
                Loading grounded Wikipedia story...
              </div>
            )}

            {error && (
              <p
                role="alert"
                className="rounded-lg border border-[#FCA5A5] bg-[#FEF2F2] p-3 text-xs text-[#991B1B]"
              >
                {error}
              </p>
            )}

            {story && !isLoading && (
              <div className="space-y-4 text-sm leading-relaxed text-[#334155]">
                <div>
                  <h3 className="text-xs font-semibold uppercase tracking-wide text-[#0F172A]">
                    Why It&apos;s Famous
                  </h3>
                  <p className="mt-1">{story.whyFamous}</p>
                </div>

                {story.historyHighlights.length > 0 && (
                  <div>
                    <h3 className="text-xs font-semibold uppercase tracking-wide text-[#0F172A]">
                      History Highlights
                    </h3>
                    <ul className="mt-1.5 space-y-1.5 text-xs">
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
                  <div className="rounded-lg bg-[#FFFBEB] p-3 text-xs text-[#78350F]">
                    <span className="font-semibold">Visitor Tip: </span>
                    {story.visitorTip}
                  </div>
                )}

                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-[#E2E8F0] pt-3 text-xs text-[#475569]">
                  <span>
                    Grounded in <span className="font-mono">{story.groundedSource}</span>
                  </span>
                  {sourceUrl && (
                    <a
                      href={sourceUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 font-medium text-[#0E7490] hover:underline"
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
          <div className="mt-4 space-y-3">
            <p className="rounded-lg border border-dashed border-[#CBD5E1] bg-[#FAFAF8] p-3 text-xs text-[#475569]">
              No Wikipedia article is linked for this local venue. Showing verified map &amp;
              dining details.
            </p>
            {place.summary && <p className="text-sm text-[#334155]">{place.summary}</p>}
          </div>
        )}

        {place.reviewSnippets && place.reviewSnippets.length > 0 && (
          <div className="mt-5 border-t border-[#E2E8F0] pt-4">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-[#0F172A]">
              Visitor Highlights
            </h3>
            <ul className="mt-2 space-y-2 text-xs text-[#334155]">
              {place.reviewSnippets.map((snippet, idx) => (
                <li key={idx} className="rounded-lg bg-[#FAFAF8] p-2.5 italic">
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
