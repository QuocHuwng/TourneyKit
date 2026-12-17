import { BrowserRouter, Route, Routes } from "react-router-dom";
import { AuthLayout } from "@/layouts/AuthLayout";
import { PublicLayout } from "@/layouts/PublicLayout";
import { ProfilePage } from "@/pages/account/ProfilePage";
import { AdminPage } from "@/pages/admin/AdminPage";
import { ForgotPasswordPage } from "@/pages/auth/ForgotPasswordPage";
import { LoginPage } from "@/pages/auth/LoginPage";
import { RegisterPage } from "@/pages/auth/RegisterPage";
import { JoinTournamentPage } from "@/pages/captain/JoinTournamentPage";
import { MyRegistrationsPage } from "@/pages/captain/MyRegistrationsPage";
import { MyTeamsPage } from "@/pages/captain/MyTeamsPage";
import { ForbiddenPage } from "@/pages/errors/ForbiddenPage";
import { NotFoundPage } from "@/pages/errors/NotFoundPage";
import { CreateTournamentPage } from "@/pages/organizer/CreateTournamentPage";
import { MyTournamentsPage } from "@/pages/organizer/MyTournamentsPage";
import { TournamentWorkspacePage } from "@/pages/organizer/TournamentWorkspacePage";
import { HomePage } from "@/pages/public/HomePage";
import { PublicTournamentPage } from "@/pages/public/PublicTournamentPage";

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route element={<PublicLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/my-tournaments" element={<MyTournamentsPage />} />
          <Route path="/my-registrations" element={<MyRegistrationsPage />} />
          <Route path="/my-teams" element={<MyTeamsPage />} />
          <Route path="/tournaments/new" element={<CreateTournamentPage />} />
          <Route path="/join/:inviteCode" element={<JoinTournamentPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          <Route path="/admin" element={<AdminPage />} />
        </Route>

        <Route element={<AuthLayout />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        </Route>

        <Route path="/t/:code" element={<PublicTournamentPage />} />
        <Route path="/organizer/tournaments/:id" element={<TournamentWorkspacePage />} />
        <Route path="/403" element={<ForbiddenPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </BrowserRouter>
  );
}
