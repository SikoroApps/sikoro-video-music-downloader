import React from 'react';
import {
  Disc3,
  Download,
  Home,
  Library,
  Search,
  Settings,
} from 'lucide-react';
import type { NavTab } from '../types/music';

interface SidebarProps {
  activeTab: NavTab;
  onSelect: (tab: NavTab) => void;
  activeDownloadsCount: number;
  favoritesCount: number;
  hasActiveTrack: boolean;
}

const NAV_ITEMS: Array<{
  id: NavTab;
  label: string;
  icon: React.FC<{ className?: string; 'aria-hidden'?: boolean }>;
}> = [
  { id: 'home', label: 'Home', icon: Home },
  { id: 'search', label: 'Search', icon: Search },
  { id: 'downloads', label: 'Downloads', icon: Download },
  { id: 'library', label: 'Library', icon: Library },
  { id: 'player', label: 'Player', icon: Disc3 },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export const Sidebar: React.FC<SidebarProps> = ({
  activeTab,
  onSelect,
  activeDownloadsCount,
  favoritesCount,
  hasActiveTrack,
}) => {
  return (
    <>
      {/* Desktop navigation rail */}
      <aside
        aria-label="Primary navigation"
        className="hidden md:flex md:w-60 md:shrink-0 md:flex-col md:border-r md:border-white/[0.07] md:bg-[#0E1117]"
      >
        <div className="flex h-16 items-center px-6 border-b border-white/[0.06]">
          <button
            type="button"
            onClick={() => onSelect('home')}
            className="flex items-center gap-2.5 text-left whitespace-nowrap shrink-0 cursor-pointer"
          >
            <svg
              width="26"
              height="26"
              viewBox="0 0 28 28"
              fill="none"
              aria-hidden="true"
              className="shrink-0"
            >
              <rect width="28" height="28" rx="8" fill="#181D27" />
              <circle cx="14" cy="14" r="9" stroke="#F0A500" strokeWidth="1.75" />
              <polygon points="12,10 19,14 12,18" fill="#F0A500" />
            </svg>
            <span className="font-display text-lg font-semibold tracking-tight text-[#F3F5F7]">
              Sikoro
            </span>
          </button>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const isActive = activeTab === item.id;
            const count =
              item.id === 'downloads' && activeDownloadsCount > 0
                ? activeDownloadsCount
                : item.id === 'library' && favoritesCount > 0
                ? favoritesCount
                : null;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelect(item.id)}
                aria-current={isActive ? 'page' : undefined}
                className={`flex w-full items-center justify-between gap-3 rounded-lg px-3.5 py-2.5 text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  isActive
                    ? 'bg-[#1A202C] text-[#F0A500]'
                    : 'text-[#A0A8B8] hover:bg-[#141922] hover:text-[#F1F3F5]'
                }`}
              >
                <span className="flex items-center gap-3">
                  <Icon className="h-[18px] w-[18px] shrink-0" aria-hidden={true} />
                  <span>{item.label}</span>
                </span>
                {count !== null && (
                  <span className="font-mono text-xs tabular-nums text-[#8B95A7]">
                    {count}
                  </span>
                )}
                {item.id === 'player' && hasActiveTrack && count === null && (
                  <span className="font-mono text-[11px] text-[#F0A500]">
                    On
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        <div className="border-t border-white/[0.06] px-6 py-4 text-xs leading-relaxed text-[#7E8799]">
          <p className="font-medium text-[#B8C0CE]">Free &amp; local-first</p>
          <p className="mt-1">
            Searches 5 live public music catalogues with no account required.
          </p>
        </div>
      </aside>

      {/* Mobile bottom tab bar (compact height <= 62px to respect sticky cap) */}
      <nav
        aria-label="Mobile navigation"
        className="fixed bottom-0 left-0 right-0 z-40 grid grid-cols-6 items-center border-t border-white/[0.08] bg-[#0E1117]/95 backdrop-blur-md md:hidden h-[58px]"
      >
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const isActive = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelect(item.id)}
              aria-current={isActive ? 'page' : undefined}
              aria-label={item.label}
              className={`relative flex h-full min-h-[44px] flex-col items-center justify-center gap-0.5 text-[10px] font-medium transition-colors cursor-pointer ${
                isActive ? 'text-[#F0A500]' : 'text-[#8F99AB]'
              }`}
            >
              <Icon className="h-[18px] w-[18px]" aria-hidden={true} />
              <span className="truncate max-w-full px-0.5">{item.label}</span>
              {item.id === 'downloads' && activeDownloadsCount > 0 && (
                <span className="absolute top-1.5 right-2.5 font-mono text-[9px] tabular-nums text-[#F0A500]">
                  {activeDownloadsCount}
                </span>
              )}
            </button>
          );
        })}
      </nav>
    </>
  );
};
