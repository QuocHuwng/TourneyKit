import axios from "axios";
import { useState } from "react";
import {
  AlertCircle,
  AlertTriangle,
  Bot,
  Eye,
  Loader2,
  Send,
  Sparkles,
  UserCog,
  X,
} from "lucide-react";
import { chatOrganizerAiApi, chatPublicAiApi } from "@/features/ai/aiApi";

interface AiAssistantDrawerProps {
  open: boolean;
  onClose: () => void;
  tournamentTitle: string;
  tournamentCode?: string;
  tournamentId?: string | number;
  eventId?: number | null;
  mode?: "PUBLIC" | "ORGANIZER";
}

interface ChatItem {
  id: string;
  sender: "user" | "ai" | "error";
  text: string;
  meta?: string;
  offlineFallback?: boolean;
  rateLimited?: boolean;
}

export function AiAssistantDrawer({
  open,
  onClose,
  tournamentTitle,
  tournamentCode,
  tournamentId,
  eventId,
  mode = "PUBLIC",
}: AiAssistantDrawerProps) {
  const isOrganizer = mode === "ORGANIZER" && tournamentId != null;
  const RoleIcon = isOrganizer ? UserCog : Eye;

  const [input, setInput] = useState("");
  const [sending, setSending] = useState(false);
  const [messages, setMessages] = useState<ChatItem[]>([
    {
      id: "welcome",
      sender: "ai",
      text: `Xin chào! Tôi là trợ lý AI của giải ${tournamentTitle}. Tôi chỉ đọc dữ liệu thật từ hệ thống đúng theo quyền truy cập của bạn và không tự thay đổi dữ liệu.`,
    },
  ]);

  if (!open) return null;

  const sendMessage = async (customText?: string) => {
    const text = (customText ?? input).trim();
    if (!text || sending) return;

    const userMsg: ChatItem = {
      id: `u-${Date.now()}`,
      sender: "user",
      text,
    };
    setMessages((prev) => [...prev, userMsg]);
    setInput("");
    setSending(true);

    try {
      const res = isOrganizer
        ? await chatOrganizerAiApi(tournamentId!, { question: text, eventId })
        : tournamentCode
          ? await chatPublicAiApi(tournamentCode, { question: text, eventId })
          : null;

      if (!res) {
        setMessages((prev) => [
          ...prev,
          {
            id: `err-${Date.now()}`,
            sender: "error",
            text: "Chưa xác định được mã giải đấu để kết nối trợ lý AI.",
          },
        ]);
        return;
      }

      const modeTag =
        res.providerMode === "OFFLINE_FALLBACK"
          ? "Chế độ dự phòng (Offline Fallback)"
          : res.cacheHit
            ? "Cache Hit (0 token)"
            : "Gemini AI";
      const src = res.dataSources.length > 0 ? ` · Nguồn: ${res.dataSources.join(", ")}` : "";

      setMessages((prev) => [
        ...prev,
        {
          id: `ai-${Date.now()}`,
          sender: "ai",
          text: res.answer,
          meta: `${modeTag}${src}`,
          offlineFallback: res.providerMode === "OFFLINE_FALLBACK",
        },
      ]);
    } catch (err) {
      let errText = "Không thể kết nối trợ lý AI. Vui lòng thử lại sau.";
      let isRateLimited = false;
      if (axios.isAxiosError(err)) {
        const status = err.response?.status;
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        if (status === 429) {
          isRateLimited = true;
          errText = msg || "Bạn đã vượt quá giới hạn lượt hỏi AI. Vui lòng đợi một lát rồi thử lại.";
        } else if (status === 403) {
          errText = msg || "Bạn không có quyền truy cập trợ lý AI ở chế độ này (403).";
        } else if (msg) {
          errText = msg;
        }
      }
      setMessages((prev) => [
        ...prev,
        {
          id: `err-${Date.now()}`,
          sender: "error",
          text: errText,
          rateLimited: isRateLimited,
        },
      ]);
    } finally {
      setSending(false);
    }
  };

  const quickPrompts = isOrganizer
    ? [
        "Tổng quan tiến độ đăng ký và xếp lịch hiện tại?",
        "Còn bao nhiêu trận chưa xác nhận kết quả?",
        "Đội nào đang dẫn đầu bảng xếp hạng?",
      ]
    : [
        "Ai đang dẫn đầu bảng xếp hạng?",
        "Các trận đấu sắp tới diễn ra lúc nào?",
        "Giải đấu có những đội nào tham gia?",
      ];

  return (
    <aside className="fixed inset-y-0 right-0 z-50 flex w-full flex-col border-l border-white/[.09] bg-[#07171d] shadow-[-24px_0_60px_rgba(0,0,0,.45)] sm:w-[400px]">
      <div className="border-b border-white/[.08] p-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <span className="flex size-10 items-center justify-center rounded-xl bg-gradient-to-br from-teal-400 to-cyan-600 text-white">
              <Bot className="size-5" />
            </span>
            <div>
              <h2 className="text-sm font-bold text-white">Trợ lý AI TourneyKit</h2>
              <div className="mt-1 flex items-center gap-1.5 text-[10px] text-emerald-400">
                <span className="size-1.5 rounded-full bg-emerald-400" /> Kết nối API thật (READ-ONLY)
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg border border-white/[.07] p-2 text-slate-400 hover:text-white"
            aria-label="Đóng trợ lý AI"
          >
            <X className="size-4" />
          </button>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10px] font-semibold ${
              isOrganizer
                ? "border-amber-400/20 bg-amber-400/[.08] text-amber-300"
                : "border-cyan-400/20 bg-cyan-400/[.07] text-cyan-300"
            }`}
          >
            <RoleIcon className="size-3" />
            {isOrganizer ? "Quyền: Ban tổ chức" : "Quyền: Khán giả công khai"}
          </span>
        </div>
        <p className="mt-2 text-[10px] text-slate-500">
          {isOrganizer
            ? "Tra cứu tiến độ vận hành giải (ẩn PII). AI không tự sửa dữ liệu."
            : "Chỉ đọc lịch đấu, đội đã duyệt và kết quả/BXH đã xác nhận công khai."}
        </p>
      </div>

      <div className="flex-1 space-y-3.5 overflow-y-auto p-4">
        {messages.map((m) =>
          m.sender === "user" ? (
            <div className="flex justify-end" key={m.id}>
              <div className="max-w-[85%] rounded-2xl rounded-br-sm bg-cyan-600 p-3.5 text-xs leading-5 text-white">
                {m.text}
              </div>
            </div>
          ) : m.sender === "error" ? (
            <div className="flex justify-start" key={m.id}>
              <div
                className={`flex max-w-[92%] items-start gap-2 rounded-2xl rounded-tl-sm border p-3.5 text-xs leading-5 ${
                  m.rateLimited
                    ? "border-amber-400/30 bg-amber-500/10 text-amber-200"
                    : "border-rose-500/30 bg-rose-500/10 text-rose-200"
                }`}
              >
                {m.rateLimited ? (
                  <AlertTriangle className="mt-0.5 size-4 shrink-0 text-amber-400" />
                ) : (
                  <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
                )}
                <span>{m.text}</span>
              </div>
            </div>
          ) : (
            <div className="flex justify-start" key={m.id}>
              <div className="max-w-[92%] rounded-2xl rounded-tl-sm border border-teal-400/15 bg-teal-400/[.07] p-3.5 text-xs leading-5 text-slate-200">
                <p className="whitespace-pre-line">{m.text}</p>
                {m.meta && (
                  <p
                    className={`mt-2 border-t border-white/[.06] pt-1.5 text-[10px] ${
                      m.offlineFallback ? "text-amber-300/80" : "text-slate-400"
                    }`}
                  >
                    {m.meta}
                  </p>
                )}
              </div>
            </div>
          )
        )}

        {sending && (
          <div className="flex justify-start">
            <div className="inline-flex items-center gap-2 rounded-2xl rounded-tl-sm border border-teal-400/15 bg-teal-400/[.07] px-3.5 py-2.5 text-xs text-teal-200">
              <Loader2 className="size-3.5 animate-spin" /> Đang phân tích dữ liệu thật...
            </div>
          </div>
        )}
      </div>

      <div className="border-t border-white/[.08] p-4">
        <div className="mb-3 flex gap-2 overflow-x-auto pb-1">
          {quickPrompts.map((prompt) => (
            <button
              type="button"
              key={prompt}
              disabled={sending}
              onClick={() => sendMessage(prompt)}
              className="shrink-0 rounded-full border border-white/[.08] px-3 py-1.5 text-[10px] text-slate-300 hover:border-teal-400/40 hover:text-white disabled:opacity-40"
            >
              {prompt}
            </button>
          ))}
        </div>
        <div className="flex items-end gap-2 rounded-xl border border-white/[.09] bg-white/[.035] p-2 focus-within:border-teal-400/40">
          <textarea
            rows={1}
            value={input}
            disabled={sending}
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
            type="button"
            disabled={sending || !input.trim()}
            onClick={() => sendMessage()}
            className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-teal-600 text-white hover:bg-teal-500 disabled:opacity-40"
            aria-label="Gửi câu hỏi"
          >
            {sending ? <Loader2 className="size-4 animate-spin" /> : <Send className="size-4" />}
          </button>
        </div>
        <p className="mt-2 flex items-center justify-center gap-1 text-center text-[9px] text-slate-500">
          <Sparkles className="size-3 text-teal-400" /> Được bảo vệ bởi Prompt Security Guard & Rate Limiter.
        </p>
      </div>
    </aside>
  );
}
