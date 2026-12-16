import { create } from "zustand";
import type { TournamentRole, UserProfile } from "@/types/common";

const TOKEN_KEY = "tourneykit_token";
const USER_KEY = "tourneykit_user";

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
    role?: TournamentRole;
    systemRole?: "USER" | "ADMIN";
  }) => void;
  logout: () => void;
}

const initialUser = loadStoredUser();

export const useAuthStore = create<AuthState>((set) => ({
  user: initialUser,
  isAuthenticated: Boolean(initialUser),
  setAuthSession: ({
    id,
    fullName,
    email,
    accessToken,
    role = "ORGANIZER",
    systemRole = "USER",
  }) => {
    const trimmedName = fullName.trim();
    const initials =
      trimmedName
        .split(" ")
        .filter(Boolean)
        .slice(-2)
        .map((w) => w[0]?.toUpperCase() || "")
        .join("") || "TK";

    const profile: UserProfile = {
      id: String(id),
      fullName: trimmedName,
      email: email.trim(),
      initials,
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
  logout: () => {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    set({
      user: null,
      isAuthenticated: false,
    });
  },
}));
