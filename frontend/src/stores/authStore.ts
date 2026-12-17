import { create } from "zustand";
import type { TournamentRole, UserProfile } from "@/types/common";

const TOKEN_KEY = "tourneykit_token";
const USER_KEY = "tourneykit_user";

function buildInitials(fullName: string): string {
  return (
    fullName
      .trim()
      .split(" ")
      .filter(Boolean)
      .slice(-2)
      .map((w) => w[0]?.toUpperCase() || "")
      .join("") || "TK"
  );
}

function loadStoredUser(): UserProfile | null {
  try {
    const token = localStorage.getItem(TOKEN_KEY);
    const raw = localStorage.getItem(USER_KEY);
    if (!token || !raw) return null;
    return JSON.parse(raw) as UserProfile;
  } catch {
    return null;
  }
}

interface AuthState {
  user: UserProfile | null;
  isAuthenticated: boolean;
  setAuthSession: (params: {
    id: string | number;
    fullName: string;
    email: string;
    accessToken: string;
    avatarUrl?: string | null;
    role?: TournamentRole;
    systemRole?: "USER" | "ADMIN";
  }) => void;
  updateUserProfile: (patch: {
    fullName?: string;
    avatarUrl?: string | null;
  }) => void;
  logout: () => void;
}

const initialUser = loadStoredUser();

export const useAuthStore = create<AuthState>((set, get) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  setAuthSession: ({
    id,
    fullName,
    email,
    accessToken,
    avatarUrl = null,
    role = "ORGANIZER",
    systemRole = "USER",
  }) => {
    const trimmedName = fullName.trim();
    const profile: UserProfile = {
      id: String(id),
      fullName: trimmedName,
      email: email.trim(),
      initials: buildInitials(trimmedName),
      avatarUrl: avatarUrl ?? null,
      role,
      systemRole,
    };

    localStorage.setItem(TOKEN_KEY, accessToken);
    localStorage.setItem(USER_KEY, JSON.stringify(profile));
    set({
      user: profile,
      isAuthenticated: true,
    });
  },
  updateUserProfile: (patch) => {
    const current = get().user;
    if (!current) return;
    const nextName = patch.fullName !== undefined ? patch.fullName.trim() : current.fullName;
    const nextAvatar = patch.avatarUrl !== undefined ? patch.avatarUrl : current.avatarUrl;
    const updated: UserProfile = {
      ...current,
      fullName: nextName,
      initials: buildInitials(nextName),
      avatarUrl: nextAvatar,
    };
    localStorage.setItem(USER_KEY, JSON.stringify(updated));
    set({ user: updated });
  },
  logout: () => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    set({
      user: null,
      isAuthenticated: false,
    });
  },
}));
