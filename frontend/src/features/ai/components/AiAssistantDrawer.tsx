import { useState } from "react";
import { Bot, Clock, Eye, Send, ShieldCheck, Sparkles, UserCog, X } from "lucide-react";
import { useAuthStore } from "@/stores/authStore";
import type { AiChatMessage, TournamentRole } from "@/types/common";

interface AiAssistantDrawerProps {
  open: boolean;
  onClose: () => void;
  tournamentTitle: string;
}

const ROLE_META: Record<
  TournamentRole,
  { label: string; scopeNote: string; icon: typeof Eye; badgeClass: string }
> = {
  SPECTATOR: {
    label: "Quyền: Khán giả",
    scopeNote: "Chỉ đọc lịch, bảng xếp hạng và dữ liệu công khai.",
    icon: Eye,
    badgeClass: "border-cyan-400/20 bg-cyan-400/[.07] text-cyan-300",
  },
  CAPTAIN: {
    label: "Quyền: Đội trưởng",
    scopeNote: "Xem dữ liệu công khai + thông tin đội của mình.",
    icon: ShieldCheck,
    badgeClass: "border-emerald-400/20 bg-emerald-400/[.08] text-emerald-300",
  },
  ORGANIZER: {
    label: "Quyền: Ban tổ chức",
    scopeNote: "Toàn quyền tra cứu nội bộ, lịch sử bốc thăm và xung đột sân.",
    icon: UserCog,
    badgeClass: "border-amber-400/20 bg-amber-400/[.08] text-amber-300",
  },
};

function buildMockAiReply(question: string, role: TournamentRole): AiChatMessage {
  const q = question.toLowerCase();
  if (q.includes("dẫn đầu") || q.includes("bảng a") || q.includes("bxh")) {
    return {
      id: `ai-${Date.now()}`,
      sender: "ai",
      text: "Tại Bảng A, FC Thunder đang dẫn đầu với 7 điểm (2 thắng, 1 hòa, hiệu số +5), theo sát là Sài Gòn United (6 điểm).",
      footerNote: "Nguồn: Công cụ đọc Bảng xếp hạng (F08) · Kiểm quyền ở Backend.",
    };
  }
  if (q.includes("nội bộ") || q.includes("email") || q.includes("số điện thoại")) {
    if (role !== "ORGANIZER") {
      return {
        id: `ai-${Date.now()}`,
        sender: "ai",
        text: "Yêu cầu bị từ chối theo phân quyền RBAC: Tài khoản hiện tại không có quyền xem thông tin liên hệ nội bộ của các đội khác.",
        footerNote: "Chính sách bảo mật AI (F14 & F16) đang được áp dụng.",
      };
    }
    return {
      id: `ai-${Date.now()}`,
      sender: "ai",
      text: "Với quyền Ban tổ chức: Hiện còn 2 đội chờ duyệt (Cyber Wolves FC — bao@cyberwolves.vn và District 7 Strikers — vinh@d7strikers.vn).",
    };
  }
  return {
    id: `ai-${Date.now()}`,
    sender: "ai",
    text: "Trận tiếp theo đáng chú ý là FC Thunder gặp Red Dragons ở lượt trận thứ 3 Bảng A:",
    highlightCard: {
      timeLabel: "11:00 · Thứ Bảy, 19/07",
      venueLabel: "Sân B, SVĐ Hoa Lư",
    },
    footerNote: "Dữ liệu đọc trực tiếp từ lịch thi đấu chính thức của giải.",
  };
}

export function AiAssistantDrawer({
  open,
  onClose,
  tournamentTitle,
}: AiAssistantDrawerProps) {
  const { user } = useAuthStore();
  const currentRole: TournamentRole = user?.role ?? "SPECTATOR";
  const roleMeta = ROLE_META[currentRole];
  const RoleIcon = roleMeta.icon;

  const [input, setInput] = useState("");
  const [messages, setMessages] = useState<AiChatMessage[]>([
    {
      id: "init-1",
      sender: "ai",
      text: `Xin chào! Tôi là trợ lý AI của giải ${tournamentTitle}. Tôi có thể tra cứu lịch đấu, kết quả và bảng xếp hạng đúng theo quyền truy cập của bạn.`,
    },
    {
      id: "init-2",
      sender: "user",
      text: "FC Thunder thi đấu tiếp theo lúc mấy giờ?",
    },
    {
      id: "init-3",
      sender: "ai",
      text: "FC Thunder sẽ gặp Red Dragons vào:",
      highlightCard: {
        timeLabel: "11:00 · Thứ Bảy, 19/07",
        venueLabel: "Sân B, SVĐ Hoa Lư",
      },
      footerNote: "Đây là trận thứ 3 của FC Thunder tại Bảng A.",
    },
  ]);

  if (!open) return null;

  const sendMessage = (customText?: string) => {
    const text = (customText ?? input).trim();
    if (!text) return;
    const userMsg: AiChatMessage = {
      id: `u-${Date.now()}`,
      sender: "user",
      text,
    };
    const reply = buildMockAiReply(text, currentRole);
    setMessages((prev) => [...prev, userMsg, reply]);
    setInput("");
  };

  return (
    <aside className="fixed inset-y-0 right-0 z-50 flex w-full flex-col border-l border-white/[.09] bg-[#07171d] shadow-[-24px_0_60px_rgba(0,0,0,.45)] sm:w-[395px]">
      <div className="border-b border-white/[.08] p-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <span className="flex size-10 items-center justify-center rounded-xl bg-gradient-to-br from-teal-400 to-cyan-600 text-white">
              <Bot className="size-5" />
            </span>
            <div>
              <h2 className="text-sm font-bold text-white">Trợ lý AI TourneyKit</h2>
              <div className="mt-1 flex items-center gap-1.5 text-[10px] text-emerald-400">
                <span className="size-1.5 rounded-full bg-emerald-400" /> Đang hoạt động
              </div>
            </div>
          </div>
          <button
            onClick={onClose}
            className="rounded-lg border border-white/[.07] p-2 text-slate-400 hover:text-white"
            aria-label="Đóng trợ lý AI"
          >
            <X className="size-4" />
          </button>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10px] font-semibold ${roleMeta.badgeClass}`}
          >
            <RoleIcon className="size-3" /> {roleMeta.label}
          </span>
        </div>
        <p className="mt-2 text-[10px] text-slate-500">{roleMeta.scopeNote}</p>
      </div>

      <div className="flex-1 space-y-4 overflow-y-auto p-4">
        {messages.map((m) =>
          m.sender === "user" ? (
            <div className="flex justify-end" key={m.id}>
              <div className="max-w-[85%] rounded-2xl rounded-br-sm bg-cyan-600 p-3.5 text-xs leading-5 text-white">
                {m.text}
              </div>
            </div>
          ) : (
            <div className="flex justify-start" key={m.id}>
              <div className="max-w-[90%] rounded-2xl rounded-tl-sm border border-teal-400/15 bg-teal-400/[.07] p-3.5 text-xs leading-5 text-slate-300">
                <p>{m.text}</p>
                {m.highlightCard && (
                  <div className="my-3 rounded-xl border border-white/[.07] bg-black/20 p-3">
                    <b className="flex items-center gap-2 text-white">
                      <Clock className="size-4 text-cyan-400" /> {m.highlightCard.timeLabel}
                    </b>
                    <span className="mt-1.5 block text-[11px] text-slate-400">
                      {m.highlightCard.venueLabel}
                    </span>
                  </div>
                )}
                {m.footerNote && (
                  <p className="mt-1.5 text-[10px] text-slate-400">{m.footerNote}</p>
                )}
              </div>
            </div>
          )
        )}
      </div>

      <div className="border-t border-white/[.08] p-4">
        <div className="mb-3 flex gap-2 overflow-x-auto pb-1">
          {[
            "Ai đang dẫn đầu bảng A?",
            "Trận tiếp theo là khi nào?",
            "Xem email liên hệ nội bộ các đội",
          ].map((prompt) => (
            <button
              key={prompt}
              onClick={() => sendMessage(prompt)}
              className="shrink-0 rounded-full border border-white/[.08] px-3 py-1.5 text-[10px] text-slate-300 hover:border-teal-400/40 hover:text-white"
            >
              {prompt}
            </button>
          ))}
        </div>
        <div className="flex items-end gap-2 rounded-xl border border-white/[.09] bg-white/[.035] p-2 focus-within:border-teal-400/40">
          <textarea
            rows={1}
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter" && !e.shiftKey) {
                e.preventDefault();
                sendMessage();
              }
            }}
            placeholder="Hỏi về lịch đấu, bảng xếp hạng..."
            className="max-h-24 flex-1 resize-none bg-transparent px-2 py-2 text-xs text-white outline-none placeholder:text-slate-600"
          />
          <button
            onClick={() => sendMessage()}
            className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-teal-600 text-white hover:bg-teal-500"
            aria-label="Gửi câu hỏi"
          >
            <Send className="size-4" />
          </button>
        </div>
        <p className="mt-2 flex items-center justify-center gap-1 text-center text-[9px] text-slate-500">
          <Sparkles className="size-3 text-teal-400" /> AI chỉ đọc dữ liệu thật qua hàm kiểm quyền backend.
        </p>
      </div>
    </aside>
  );
}
