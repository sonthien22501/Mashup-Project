import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { SpotStoryDrawer } from './SpotStoryDrawer';
import type { Place } from '../api/schemas';
import * as apiClient from '../api/client';

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    getSpotStory: vi.fn(),
  };
});

const mockedGetSpotStory = vi.mocked(apiClient.getSpotStory);

const wikiPlace: Place = {
  id: 'wiki-3031865',
  name: 'Imperial Palace of Goslar',
  category: 'SIGHT',
  lat: 51.9026,
  lon: 10.4256,
  distanceMeters: 1100,
  indoor: false,
  source: 'WIKIPEDIA',
  pageId: 3031865,
  wikiLang: 'de',
  summary: 'Historic Romanesque palace built in the 11th century.',
  thumbnailUrl: 'https://upload.wikimedia.org/example.jpg',
  sourceUrl: 'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
  rating: 4.7,
  reviewCount: 412,
  priceLevel: '€',
  cuisine: null,
  openingHours: '10:00–17:00',
  reviewSnippets: ['Stunning imperial hall'],
};

const localDiningPlace: Place = {
  id: 'osm-777',
  name: 'Ratskeller Goslar',
  category: 'RESTAURANT',
  lat: 51.906,
  lon: 10.429,
  distanceMeters: 750,
  indoor: true,
  source: 'GEOAPIFY',
  pageId: null,
  wikiLang: null,
  sourceUrl: 'https://ratskeller-goslar.de',
  rating: 4.4,
  reviewCount: 120,
  priceLevel: '€€',
  cuisine: 'german;regional',
  openingHours: 'We-Th 15:00-21:00; Fr-Sa 12:00-22:00',
  reviewSnippets: ['Cozy cellar atmosphere', 'Great local trout'],
  address: 'Markt 1, 38640 Goslar, Germany',
  phone: '+49 5321 12345',
  dietaryOptions: ['Vegetarian'],
  facilities: ['Outdoor seating', 'Wheelchair accessible'],
};

describe('SpotStoryDrawer', () => {
  beforeEach(() => {
    mockedGetSpotStory.mockReset();
    mockedGetSpotStory.mockResolvedValue({
      pageId: 3031865,
      title: 'Kaiserpfalz Goslar',
      wikiLang: 'de',
      targetLang: 'en',
      thumbnailUrl: 'https://upload.wikimedia.org/story.jpg',
      sourceUrl: 'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
      whyFamous: 'Medieval imperial residence of German kings.',
      historyHighlights: ['Built under Emperor Henry III around 1050.'],
      visitorTip: 'Book an audio guide for the wall murals.',
      groundedSource: 'de.wikipedia.org',
      generationMode: 'LLM',
      fallbackUsed: false,
      status: 'COMPLETE',
      warnings: [],
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('fetches grounded Wikipedia story and re-fetches when switching language', async () => {
    const user = userEvent.setup();
    render(
      <SpotStoryDrawer
        place={wikiPlace}
        defaultTargetLang="en"
        onClose={vi.fn()}
      />,
    );

    expect(await screen.findByText(/Medieval imperial residence/i)).toBeInTheDocument();
    expect(screen.getByText(/Built under Emperor Henry III/i)).toBeInTheDocument();
    expect(screen.getByText(/Book an audio guide/i)).toBeInTheDocument();
    expect(screen.getByText(/Stunning imperial hall/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Wikipedia/i })).toHaveAttribute(
      'href',
      'https://de.wikipedia.org/wiki/Kaiserpfalz_Goslar',
    );
    expect(screen.getByRole('img', { name: /Imperial Palace of Goslar/i })).toHaveAttribute(
      'src',
      'https://upload.wikimedia.org/story.jpg',
    );

    expect(mockedGetSpotStory).toHaveBeenCalledWith(
      {
        pageId: 3031865,
        wikiLang: 'de',
        targetLang: 'en',
        placeName: 'Imperial Palace of Goslar',
      },
      expect.any(AbortSignal),
    );

    await user.click(screen.getByRole('button', { name: 'DE' }));

    await waitFor(() => {
      expect(mockedGetSpotStory).toHaveBeenCalledWith(
        {
          pageId: 3031865,
          wikiLang: 'de',
          targetLang: 'de',
          placeName: 'Imperial Palace of Goslar',
        },
        expect.any(AbortSignal),
      );
    });
  });

  it('does NOT call getSpotStory for non-Wikipedia local dining places and renders rich details', async () => {
    render(
      <SpotStoryDrawer
        place={localDiningPlace}
        destination="Goslar"
        tripDate="2026-12-23"
        isPublicHoliday={false}
        defaultTargetLang="en"
        onClose={vi.fn()}
      />,
    );

    expect(screen.getByText(/Dining Details/i)).toBeInTheDocument();
    expect(screen.getByText(/German · Regional/i)).toBeInTheDocument();
    expect(screen.getByText(/Markt 1, 38640 Goslar, Germany/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /\+49 5321 12345/i })).toHaveAttribute(
      'href',
      'tel:+49 5321 12345',
    );
    expect(screen.getByText('Vegetarian')).toBeInTheDocument();
    expect(screen.getByText('Outdoor seating')).toBeInTheDocument();
    expect(screen.getByText('Wheelchair accessible')).toBeInTheDocument();
    expect(screen.getByText(/We-Th 15:00-21:00; Fr-Sa 12:00-22:00/i)).toBeInTheDocument();
    expect(
      screen.getByRole('link', { name: /Check Reviews on Google Maps/i }),
    ).toHaveAttribute(
      'href',
      `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent('Ratskeller Goslar, Goslar')}`,
    );
    expect(screen.getByText(/Cozy cellar atmosphere/i)).toBeInTheDocument();
    expect(screen.queryByText(/No Wikipedia article is linked/i)).not.toBeInTheDocument();
    expect(mockedGetSpotStory).not.toHaveBeenCalled();
  });

  it('does not render Official Website link for unsafe URL schemes', () => {
    render(
      <SpotStoryDrawer
        place={{
          ...localDiningPlace,
          sourceUrl: 'javascript:alert(1)',
        }}
        destination="Goslar"
        defaultTargetLang="en"
        onClose={vi.fn()}
      />,
    );

    expect(screen.queryByRole('link', { name: /Official Website/i })).not.toBeInTheDocument();
  });

  it('handles unavailable Web Speech API gracefully and cancels speech on stop/unmount', async () => {
    const user = userEvent.setup();

    // Unavailable case
    Object.defineProperty(window, 'speechSynthesis', {
      value: undefined,
      configurable: true,
      writable: true,
    });
    const { unmount: unmountNoTts } = render(
      <SpotStoryDrawer
        place={wikiPlace}
        defaultTargetLang="en"
        onClose={vi.fn()}
      />,
    );
    await screen.findByText(/Medieval imperial residence/i);
    const disabledListen = screen.queryByRole('button', { name: /Listen/i });
    if (disabledListen) {
      expect(disabledListen).toBeDisabled();
    }
    unmountNoTts();

    // Available case
    const speakMock = vi.fn();
    const cancelMock = vi.fn();
    Object.defineProperty(window, 'speechSynthesis', {
      value: { speak: speakMock, cancel: cancelMock },
      configurable: true,
      writable: true,
    });
    class FakeUtterance {
      text: string;
      lang = '';
      onend: (() => void) | null = null;
      onerror: (() => void) | null = null;
      constructor(text: string) {
        this.text = text;
      }
    }
    vi.stubGlobal('SpeechSynthesisUtterance', FakeUtterance);

    const { unmount } = render(
      <SpotStoryDrawer
        place={wikiPlace}
        defaultTargetLang="en"
        onClose={vi.fn()}
      />,
    );
    await screen.findByText(/Medieval imperial residence/i);

    await user.click(screen.getByRole('button', { name: /Listen/i }));
    expect(speakMock).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /Stop/i }));
    expect(cancelMock).toHaveBeenCalled();

    cancelMock.mockClear();
    unmount();
    expect(cancelMock).toHaveBeenCalled();
  });
});
