import React, { useState, useRef, useEffect } from 'react';
import { getAccessToken, getApiBaseUrl } from '@/api/client';
import { useAuth } from '@/store/AuthContext';
import { MessageSquare, X, Send, Bot, FileText, Sparkles, Loader2, CheckCircle2, AlertCircle, ChevronDown, ChevronRight, FileDown, Download } from 'lucide-react';

interface ReasoningStep {
  step: number;
  thought: string;
}

interface ActionStep {
  step: number;
  tool?: string;
  label: string;
  status: 'CALLING_TOOL' | 'SUCCESS' | 'ERROR';
}

export interface DownloadableFile {
  fileName: string;
  content: string;
  downloadUrl?: string;
  size?: number;
}

interface Message {
  sender: 'user' | 'assistant';
  text: string;
  chunks?: Array<any>;
  steps?: ActionStep[];
  reasoningSteps?: ReasoningStep[];
  isThinking?: boolean;
  statusMessage?: string;
  file?: DownloadableFile;
}

const cleanPlainText = (text: string): string => {
  if (!text) return '';
  return text
    .replace(/\*\*/g, '')
    .replace(/(^|\n)\s*\*\s+/g, '$1- ')
    .replace(/\*([^*]+)\*/g, '$1')
    .trim();
};

const renderInlineStyles = (text: string): React.ReactNode => {
  const parts = text.split(/(\*\*[^*]+\*\*)/g);
  return parts.map((part, i) => {
    if (part.startsWith('**') && part.endsWith('**')) {
      return <strong key={i} className="font-semibold text-foreground">{part.slice(2, -2)}</strong>;
    }
    return part;
  });
};

const renderFormattedContent = (content: string): React.ReactNode => {
  if (!content) return null;

  const lines = content.split('\n');
  const elements: React.ReactNode[] = [];
  let listItems: string[] = [];

  const flushList = (keyPrefix: string) => {
    if (listItems.length > 0) {
      elements.push(
        <ul key={`${keyPrefix}-list`} className="space-y-1 my-1.5 pl-4 list-disc marker:text-indigo-500 text-xs sm:text-sm">
          {listItems.map((item, i) => (
            <li key={i} className="leading-relaxed text-foreground/90">
              {renderInlineStyles(item)}
            </li>
          ))}
        </ul>
      );
      listItems = [];
    }
  };

  lines.forEach((rawLine, idx) => {
    const line = rawLine.trim();

    if (!line) {
      flushList(`flush-${idx}`);
      return;
    }

    if (line.startsWith('# ')) {
      flushList(`h1-${idx}`);
      elements.push(
        <h1 key={`h1-${idx}`} className="text-base sm:text-lg font-bold text-indigo-900 dark:text-indigo-200 mt-3 mb-1.5 pb-1 border-b border-indigo-200/50 dark:border-indigo-800/40">
          {line.substring(2)}
        </h1>
      );
    } else if (line.startsWith('## ')) {
      flushList(`h2-${idx}`);
      elements.push(
        <h2 key={`h2-${idx}`} className="text-sm sm:text-base font-semibold text-indigo-700 dark:text-indigo-300 mt-2.5 mb-1 pb-0.5 border-b border-border/40">
          {line.substring(3)}
        </h2>
      );
    } else if (line.startsWith('### ')) {
      flushList(`h3-${idx}`);
      elements.push(
        <h3 key={`h3-${idx}`} className="text-xs sm:text-sm font-semibold text-foreground/90 mt-2 mb-0.5">
          {line.substring(4)}
        </h3>
      );
    } else if (line === '---' || line === '***' || line === '___') {
      flushList(`hr-${idx}`);
      elements.push(<hr key={`hr-${idx}`} className="my-2 border-border/60" />);
    } else if (line.startsWith('- ') || line.startsWith('* ')) {
      listItems.push(line.substring(2));
    } else if (/^\d+\.\s+/.test(line)) {
      flushList(`num-${idx}`);
      elements.push(
        <div key={`num-${idx}`} className="text-xs sm:text-sm leading-relaxed my-1 pl-1 text-foreground/90">
          <span className="font-semibold text-indigo-600 dark:text-indigo-400 mr-1.5">{line.match(/^\d+\./)?.[0]}</span>
          {renderInlineStyles(line.replace(/^\d+\.\s+/, ''))}
        </div>
      );
    } else {
      flushList(`p-${idx}`);
      elements.push(
        <p key={`p-${idx}`} className="text-xs sm:text-sm leading-relaxed my-1 text-foreground/90">
          {renderInlineStyles(line)}
        </p>
      );
    }
  });

  flushList('final');
  return <div className="space-y-1">{elements}</div>;
};

const ReasoningPanel: React.FC<{ steps?: ReasoningStep[] }> = ({ steps }) => {
  const [expanded, setExpanded] = useState(false);

  if (!steps || steps.length === 0) return null;

  return (
    <div className="mb-2.5 rounded-xl border border-indigo-200/60 dark:border-indigo-800/40 bg-indigo-50/50 dark:bg-indigo-950/20 overflow-hidden text-xs">
      <button
        type="button"
        onClick={() => setExpanded(!expanded)}
        className="w-full px-2.5 py-1.5 flex items-center justify-between text-indigo-700 dark:text-indigo-300 font-medium hover:bg-indigo-100/50 dark:hover:bg-indigo-900/30 transition-colors text-left cursor-pointer border-0 bg-transparent"
      >
        <span className="flex items-center gap-1.5">
          <span>🧠</span>
          <span>Quá trình suy luận ({steps.length} bước)</span>
        </span>
        {expanded ? <ChevronDown className="w-3.5 h-3.5" /> : <ChevronRight className="w-3.5 h-3.5" />}
      </button>
      {expanded && (
        <div className="px-2.5 pb-2 pt-1 space-y-1.5 border-t border-indigo-200/40 dark:border-indigo-800/30 text-[11px] text-slate-600 dark:text-zinc-400">
          {steps.map((s, idx) => (
            <div key={idx} className="leading-relaxed bg-white/70 dark:bg-zinc-900/60 p-2 rounded-lg border border-indigo-100 dark:border-indigo-900/40">
              <div className="font-semibold text-indigo-600 dark:text-indigo-400 mb-0.5">Bước {s.step}:</div>
              <div className="italic whitespace-pre-wrap">{cleanPlainText(s.thought)}</div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

const INITIAL_MESSAGE: Message = {
  sender: 'assistant',
  text: 'Trợ lý EAP AI: Hỗ trợ điều hướng công cụ hệ thống và tra cứu tài liệu nội bộ.'
};

export const ChatWidget: React.FC = () => {
  const { user, isAuthenticated, loading: authLoading } = useAuth();
  const [isOpen, setIsOpen] = useState(false);
  const [input, setInput] = useState('');
  const [messages, setMessages] = useState<Message[]>([INITIAL_MESSAGE]);
  const [loading, setLoading] = useState(false);
  const chatEndRef = useRef<HTMLDivElement>(null);
  const prevUserIdRef = useRef<string | null>(null);

  // Tự động làm sạch toàn bộ cuộc hội thoại cũ khi đổi tài khoản hoặc khi đăng xuất
  useEffect(() => {
    if (user?.id) {
      if (prevUserIdRef.current && prevUserIdRef.current !== user.id) {
        setMessages([INITIAL_MESSAGE]);
        setIsOpen(false);
        setInput('');
      }
      prevUserIdRef.current = user.id;
    } else {
      setMessages([INITIAL_MESSAGE]);
      setIsOpen(false);
      setInput('');
      prevUserIdRef.current = null;
    }
  }, [user?.id, isAuthenticated]);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, isOpen, loading]);

  if (authLoading || !isAuthenticated) {
    return null;
  }

  const handleDownloadFile = async (file: DownloadableFile) => {
    if (!file) return;

    // Ưu tiên tải trực tiếp từ backend API (đặc biệt là tệp PDF khổ A4)
    if (file.downloadUrl) {
      try {
        const token = getAccessToken();
        const baseUrl = getApiBaseUrl();
        const fullUrl = file.downloadUrl.startsWith('http') ? file.downloadUrl : `${baseUrl}${file.downloadUrl}`;
        const resp = await fetch(fullUrl, {
          headers: {
            ...(token ? { 'Authorization': `Bearer ${token}` } : {})
          },
          credentials: 'include'
        });
        if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
        const blob = await resp.blob();
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = file.fileName || 'Bao_cao.pdf';
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
        return;
      } catch (err) {
        console.error('Lỗi khi tải file qua API downloadUrl:', err);
      }
    }

    // Fallback nếu không có downloadUrl
    if (file.content) {
      const isPdf = file.fileName?.endsWith('.pdf');
      const blob = new Blob([file.content], { type: isPdf ? 'application/pdf' : 'text/markdown;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = file.fileName || (isPdf ? 'Bao_cao.pdf' : 'Bao_cao.md');
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      URL.revokeObjectURL(url);
    }
  };

  const handleSend = async () => {
    if (!input.trim() || loading) return;
    const userMessage = input.trim();
    setInput('');

    // Append user message and placeholder assistant message
    setMessages(prev => [
      ...prev,
      { sender: 'user', text: userMessage },
      { 
        sender: 'assistant', 
        text: '', 
        isThinking: true, 
        statusMessage: 'Đang tiếp nhận yêu cầu...',
        steps: [] 
      }
    ]);
    setLoading(true);
    let terminalEventReceived = false;

    try {
      const token = getAccessToken();
      const baseUrl = getApiBaseUrl();
      const url = `${baseUrl}/api/v1/ai/assistant/chat/stream`;

      const response = await fetch(url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(token ? { 'Authorization': `Bearer ${token}` } : {})
        },
        credentials: 'include',
        body: JSON.stringify({ message: userMessage })
      });

      if (!response.ok) {
        if (response.status === 401) {
          throw new Error('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
        } else if (response.status === 403) {
          throw new Error('Bạn không có quyền thực hiện yêu cầu này.');
        } else {
          throw new Error('Không thể kết nối tới Trợ lý AI. Vui lòng thử lại sau.');
        }
      }

      const reader = response.body?.getReader();
      if (!reader) {
        throw new Error('Không thể thiết lập luồng dữ liệu thời gian thực.');
      }

      const decoder = new TextDecoder('utf-8');
      let buffer = '';

      while (true) {
        const { done, value } = await reader.read();
        if (done) break;

        buffer += decoder.decode(value, { stream: true });
        const blocks = buffer.split('\n\n');
        buffer = blocks.pop() || '';

        for (const block of blocks) {
          if (!block.trim()) continue;

          let eventName = 'message';
          const dataLines: string[] = [];

          for (const rawLine of block.split('\n')) {
            const trimmed = rawLine.trim();
            if (trimmed.startsWith('event:')) {
              eventName = trimmed.substring(6).trim();
            } else if (rawLine.startsWith('data:')) {
              let val = rawLine.substring(5);
              if (val.startsWith(' ')) val = val.substring(1);
              dataLines.push(val);
            }
          }

          const dataStr = dataLines.join('\n');

          if (eventName === 'heartbeat') {
            // Nhịp tim 15s giữ kết nối, bỏ qua không cần render
            continue;
          }

          if (eventName === 'final_result') {
            terminalEventReceived = true;
            let reportText = dataStr;
            let fileName = 'Bao_cao_nghien_cuu.md';
            let downloadUrl = '';
            try {
              const parsed = JSON.parse(dataStr);
              if (parsed && typeof parsed === 'object') {
                reportText = parsed.report || parsed.text || parsed.content || dataStr;
                fileName = parsed.fileName || fileName;
                downloadUrl = parsed.downloadUrl || '';
              }
            } catch {
              // dataStr is raw string
            }
            setMessages(prev => {
              const updated = [...prev];
              const lastMsg = { ...updated[updated.length - 1] };
              if (lastMsg.sender !== 'assistant') return prev;
              lastMsg.text = reportText;
              lastMsg.isThinking = false;
              lastMsg.statusMessage = undefined;
              lastMsg.file = {
                fileName,
                content: reportText,
                downloadUrl,
                size: new Blob([reportText]).size
              };
              updated[updated.length - 1] = lastMsg;
              return updated;
            });
            continue;
          }

          if (eventName === 'done') {
            terminalEventReceived = true;
            setMessages(prev => {
              const updated = [...prev];
              const lastMsg = { ...updated[updated.length - 1] };
              if (lastMsg.sender !== 'assistant') return prev;
              lastMsg.isThinking = false;
              lastMsg.statusMessage = undefined;
              if (lastMsg.steps && lastMsg.steps.length > 0) {
                lastMsg.steps = lastMsg.steps.map(s =>
                  s.status === 'CALLING_TOOL' ? { ...s, status: 'SUCCESS' as const } : s
                );
              }
              updated[updated.length - 1] = lastMsg;
              return updated;
            });
            continue;
          }

          try {
            const eventData = JSON.parse(dataStr);

            setMessages(prev => {
              const updated = [...prev];
              const lastMsg = { ...updated[updated.length - 1] };
              if (lastMsg.sender !== 'assistant') return prev;

              if (eventName === 'agent_status') {
                lastMsg.statusMessage = eventData.message || '🧭 Đang xử lý quy trình đa tác tử...';
                lastMsg.isThinking = true;
              } else if (eventName === 'agent_thought') {
                const currentReasoning = [...(lastMsg.reasoningSteps || [])];
                const thoughtText = eventData.thought || '';
                if (thoughtText) {
                  const agentTag = eventData.agent ? `[${eventData.agent.toUpperCase()}] ` : '';
                  currentReasoning.push({
                    step: currentReasoning.length + 1,
                    thought: `${agentTag}${thoughtText}`
                  });
                  lastMsg.reasoningSteps = currentReasoning;
                }
                lastMsg.isThinking = true;
              } else if (eventName === 'agent_feedback') {
                lastMsg.statusMessage = `💬 Phản hồi: ${eventData.feedback || ''}`;
                lastMsg.isThinking = true;
              } else if (eventName === 'final_result') {
                const report = eventData.report || '';
                lastMsg.text = report;
                lastMsg.isThinking = false;
                lastMsg.statusMessage = undefined;
                lastMsg.file = {
                  fileName: eventData.fileName || 'Bao_cao.pdf',
                  content: report,
                  downloadUrl: eventData.downloadUrl,
                  size: new Blob([report]).size
                };
              } else if (eventName === 'warning_result') {
                terminalEventReceived = true;
                const report = eventData.report || '';
                const warning = eventData.warning || '';
                const fullText = warning ? `${warning}\n\n---\n\n${report}` : report;
                lastMsg.text = fullText;
                lastMsg.isThinking = false;
                lastMsg.statusMessage = undefined;
                lastMsg.file = {
                  fileName: eventData.fileName || 'Bao_cao_kem_canh_bao.pdf',
                  content: fullText,
                  downloadUrl: eventData.downloadUrl,
                  size: new Blob([fullText]).size
                };
              } else if (eventName === 'thinking') {
                lastMsg.statusMessage = eventData.message || 'Đang phân tích yêu cầu...';
                lastMsg.isThinking = true;
              } else if (eventName === 'reasoning') {
                const currentReasoning = [...(lastMsg.reasoningSteps || [])];
                const thoughtText = eventData.thought || eventData.text || '';
                if (thoughtText) {
                  currentReasoning.push({
                    step: eventData.step ?? (currentReasoning.length + 1),
                    thought: thoughtText
                  });
                  lastMsg.reasoningSteps = currentReasoning;
                }
                lastMsg.statusMessage = '🧠 Đang suy luận bước ' + (eventData.step ?? currentReasoning.length) + '...';
                lastMsg.isThinking = true;
              } else if (eventName === 'action_start') {
                lastMsg.statusMessage = eventData.label || 'Đang thực hiện công cụ...';
                const currentSteps = [...(lastMsg.steps || [])];
                currentSteps.push({
                  step: eventData.step ?? currentSteps.length + 1,
                  tool: eventData.tool,
                  label: eventData.label,
                  status: 'CALLING_TOOL'
                });
                lastMsg.steps = currentSteps;
              } else if (eventName === 'action_end') {
                const currentSteps = [...(lastMsg.steps || [])];
                const stepIdx = currentSteps.findLastIndex?.(s => s.tool === eventData.tool) ?? 
                                currentSteps.findIndex(s => s.tool === eventData.tool);
                if (stepIdx !== -1) {
                  currentSteps[stepIdx] = {
                    ...currentSteps[stepIdx],
                    label: eventData.label || currentSteps[stepIdx].label,
                    status: eventData.status === 'SUCCESS' ? 'SUCCESS' : 'ERROR'
                  };
                } else {
                  currentSteps.push({
                    step: eventData.step ?? currentSteps.length + 1,
                    tool: eventData.tool,
                    label: eventData.label,
                    status: 'SUCCESS'
                  });
                }
                lastMsg.steps = currentSteps;
                lastMsg.statusMessage = eventData.label;
              } else if (eventName === 'content') {
                terminalEventReceived = true;
                const contentText = eventData.text || '';
                lastMsg.text = contentText;
                if (eventData.fileName) {
                  lastMsg.file = {
                    fileName: eventData.fileName,
                    content: contentText,
                    downloadUrl: eventData.downloadUrl,
                    size: new Blob([contentText]).size
                  };
                }
                if (eventData.chunks && Array.isArray(eventData.chunks)) {
                  lastMsg.chunks = eventData.chunks;
                }
                lastMsg.isThinking = false;
                lastMsg.statusMessage = undefined;
              } else if (eventName === 'error') {
                terminalEventReceived = true;
                const errMsg = eventData.message ? cleanPlainText(eventData.message) : 'Có lỗi xảy ra trong quá trình xử lý.';
                lastMsg.text = errMsg.startsWith('⚠️') ? errMsg : `⚠️ ${errMsg}`;
                lastMsg.isThinking = false;
                lastMsg.statusMessage = undefined;
                if (lastMsg.steps && lastMsg.steps.length > 0) {
                  lastMsg.steps = lastMsg.steps.map(s =>
                    s.status === 'CALLING_TOOL' ? { ...s, status: 'ERROR' as const } : s
                  );
                }
              } else if (eventName === 'done') {
                terminalEventReceived = true;
                lastMsg.isThinking = false;
                lastMsg.statusMessage = undefined;
                if (lastMsg.steps && lastMsg.steps.length > 0) {
                  lastMsg.steps = lastMsg.steps.map(s =>
                    s.status === 'CALLING_TOOL' ? { ...s, status: 'SUCCESS' as const } : s
                  );
                }
              }

              updated[updated.length - 1] = lastMsg;
              return updated;
            });
          } catch (err) {
            console.error('Lỗi khi đọc sự kiện SSE:', err, dataStr);
          }
        }
      }
    } catch (error: any) {
      setMessages(prev => {
        const updated = [...prev];
        const lastMsg = { ...updated[updated.length - 1] };
        if (lastMsg && lastMsg.sender === 'assistant') {
          const rawErr = error?.message || 'Hệ thống đang gặp sự cố kết nối, xin vui lòng thử lại sau.';
          lastMsg.text = cleanPlainText(rawErr);
          lastMsg.isThinking = false;
          lastMsg.statusMessage = undefined;
          if (lastMsg.steps && lastMsg.steps.length > 0) {
            lastMsg.steps = lastMsg.steps.map(s =>
              s.status === 'CALLING_TOOL' ? { ...s, status: 'ERROR' as const } : s
            );
          }
          updated[updated.length - 1] = lastMsg;
          return updated;
        }
        return [...prev, {
          sender: 'assistant',
          text: cleanPlainText(error?.message || 'Hệ thống đang gặp sự cố kết nối, xin vui lòng thử lại sau.')
        }];
      });
    } finally {
      setLoading(false);
      setMessages(prev => {
        const updated = [...prev];
        const lastMsg = { ...updated[updated.length - 1] };
        if (lastMsg && lastMsg.sender === 'assistant') {
          lastMsg.isThinking = false;
          lastMsg.statusMessage = undefined;
          if (lastMsg.steps && lastMsg.steps.length > 0) {
            lastMsg.steps = lastMsg.steps.map(s =>
              s.status === 'CALLING_TOOL' ? { ...s, status: (terminalEventReceived ? 'SUCCESS' : 'ERROR') as 'SUCCESS' | 'ERROR' } : s
            );
          }
          // Nếu không có cả text lẫn steps mà luồng đã kết thúc
          if (!lastMsg.text && (!lastMsg.steps || lastMsg.steps.length === 0)) {
            if (terminalEventReceived) {
              lastMsg.text = 'Đã hoàn tất xử lý yêu cầu.';
            } else {
              lastMsg.text = '⚠️ Kết nối tới Trợ lý AI bị gián đoạn hoặc quá thời gian chờ (SSE Timeout). Vui lòng thử lại hoặc tải lại trang.';
            }
          } else if (!lastMsg.text && !terminalEventReceived) {
            lastMsg.text = '⚠️ Quá trình thực thi bị gián đoạn trước khi hoàn tất.';
          }
          updated[updated.length - 1] = lastMsg;
        }
        return updated;
      });
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    handleSend();
  };

  return (
    <div className="fixed bottom-6 right-6 z-50 font-sans">
      <style>{`
        @keyframes chat-pop {
          0% { transform: scale(0.9) translateY(15px); opacity: 0; }
          100% { transform: scale(1) translateY(0); opacity: 1; }
        }
        .animate-chat-pop {
          animation: chat-pop 0.28s cubic-bezier(0.34, 1.56, 0.64, 1) forwards;
        }
        @keyframes pulse-dot {
          0%, 100% { opacity: 1; transform: scale(1); }
          50% { opacity: 0.4; transform: scale(0.9); }
        }
        .animate-pulse-dot {
          animation: pulse-dot 2s cubic-bezier(0.4, 0, 0.6, 1) infinite;
        }
      `}</style>

      {/* 1. Sleek Floating Trigger Icon */}
      <button
        onClick={() => setIsOpen(!isOpen)}
        className="w-14 h-14 rounded-full bg-gradient-to-tr from-primary to-indigo-600 hover:from-primary/90 hover:to-indigo-700 text-white shadow-lg hover:shadow-xl shadow-indigo-500/20 flex items-center justify-center transition-all transform hover:scale-105 active:scale-95 cursor-pointer relative group border border-white/10"
        title="Trò chuyện hỗ trợ"
      >
        <div className="flex items-center justify-center">
          {isOpen ? (
            <X className="w-6 h-6 transition-transform duration-200" />
          ) : (
            <MessageSquare className="w-6 h-6 transition-transform duration-200" />
          )}
        </div>
      </button>

      {/* 2. Professional Styled Chat Window */}
      {isOpen && (
        <div className="absolute bottom-18 right-0 w-[420px] h-[560px] bg-card text-foreground rounded-2xl shadow-2xl border border-border/80 flex flex-col overflow-hidden animate-chat-pop">
          {/* Header */}
          <div className="bg-slate-900 dark:bg-zinc-950 text-white p-4 flex items-center justify-between relative select-none border-b border-white/5">
            <div className="flex items-center space-x-3">
              {/* Bot Avatar */}
              <div className="w-9 h-9 rounded-xl bg-gradient-to-tr from-indigo-500 to-purple-600 flex items-center justify-center shadow-md">
                <Bot className="w-5 h-5 text-white" />
              </div>
              <div>
                <h3 className="font-semibold text-sm leading-none">Trợ lý EAP AI</h3>
                <span className="flex items-center text-[10px] text-emerald-400 font-medium mt-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 mr-1 animate-pulse-dot"></span>
                  Tự chủ xâu chuỗi tác vụ
                </span>
              </div>
            </div>
            <button 
              onClick={() => setIsOpen(false)} 
              className="text-slate-400 hover:text-white transition-colors cursor-pointer bg-transparent border-0 outline-none p-1 flex items-center justify-center"
            >
              <X className="w-5 h-5" />
            </button>
          </div>

          {/* Messages Area */}
          <div className="flex-1 p-4 overflow-y-auto bg-slate-50/50 dark:bg-zinc-900/40 space-y-4">
            {messages.map((msg, index) => (
              <div key={index} className={`flex ${msg.sender === 'user' ? 'justify-end' : 'justify-start items-start gap-2.5'}`}>
                {msg.sender === 'assistant' && (
                  <div className="w-7 h-7 rounded-lg bg-gradient-to-tr from-indigo-500 to-purple-600 flex items-center justify-center text-white flex-shrink-0 shadow-sm mt-0.5">
                    <Sparkles className="w-4 h-4" />
                  </div>
                )}
                <div className={`max-w-[85%] p-3.5 rounded-2xl shadow-sm ${
                  msg.sender === 'user' 
                    ? 'bg-primary text-primary-foreground rounded-tr-none' 
                    : 'bg-card text-foreground border border-border/80 rounded-tl-none'
                }`}>
                  {/* Reasoning Process (Collapsible Panel) */}
                  <ReasoningPanel steps={msg.reasoningSteps} />

                  {/* Action Steps Executed (Action Stepper) */}
                  {msg.steps && msg.steps.length > 0 && (
                    <div className="mb-2.5 space-y-1.5 pb-2 border-b border-border/60">
                      {msg.steps.map((step, sIdx) => (
                        <div key={sIdx} className="flex items-center gap-2 text-xs font-medium text-muted-foreground bg-secondary/40 dark:bg-secondary/20 px-2.5 py-1.5 rounded-lg border border-border/40">
                          {step.status === 'CALLING_TOOL' ? (
                            <Loader2 className="w-3.5 h-3.5 text-indigo-500 animate-spin shrink-0" />
                          ) : step.status === 'SUCCESS' ? (
                            <CheckCircle2 className="w-3.5 h-3.5 text-emerald-500 shrink-0" />
                          ) : (
                            <AlertCircle className="w-3.5 h-3.5 text-rose-500 shrink-0" />
                          )}
                          <span className="truncate">{step.label}</span>
                        </div>
                      ))}
                    </div>
                  )}

                  {/* Message Content with Rich Typography */}
                  {msg.text && (
                    <div className="text-sm leading-relaxed">
                      {msg.sender === 'user' ? (
                        <p className="whitespace-pre-wrap">{msg.text}</p>
                      ) : (
                        renderFormattedContent(msg.text)
                      )}
                    </div>
                  )}

                  {/* Downloadable File Attachment Card (Red PDF Theme / Markdown fallback) */}
                  {msg.file && (
                    <div className={`mt-3 p-3 rounded-xl border shadow-sm flex items-center justify-between gap-3 ${
                      msg.file.fileName?.endsWith('.pdf')
                        ? 'bg-gradient-to-r from-red-50/90 to-rose-50/90 dark:from-red-950/40 dark:to-rose-950/40 border-red-200/80 dark:border-red-800/60'
                        : 'bg-gradient-to-r from-indigo-50/90 to-purple-50/90 dark:from-indigo-950/40 dark:to-purple-950/40 border-indigo-200/80 dark:border-indigo-800/60'
                    }`}>
                      <div className="flex items-center gap-2.5 min-w-0">
                        <div className={`w-10 h-10 rounded-xl text-white flex items-center justify-center shrink-0 shadow-sm ${
                          msg.file.fileName?.endsWith('.pdf')
                            ? 'bg-gradient-to-br from-red-600 to-rose-600'
                            : 'bg-gradient-to-br from-indigo-600 to-purple-600'
                        }`}>
                          {msg.file.fileName?.endsWith('.pdf') ? (
                            <FileText className="w-5 h-5 text-white" />
                          ) : (
                            <FileDown className="w-5 h-5 text-white" />
                          )}
                        </div>
                        <div className="min-w-0">
                          <p className="text-xs font-semibold text-slate-800 dark:text-zinc-100 truncate" title={msg.file.fileName}>
                            {msg.file.fileName}
                          </p>
                          <p className="text-[10px] text-muted-foreground flex items-center gap-1">
                            {msg.file.fileName?.endsWith('.pdf') ? (
                              <span className="font-medium text-red-600 dark:text-red-400">Tệp báo cáo PDF (Khổ A4) • Đã nghiệm thu</span>
                            ) : (
                              <span>Tệp báo cáo Markdown • {(msg.file.size ? (msg.file.size / 1024).toFixed(1) : '1.0')} KB</span>
                            )}
                          </p>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleDownloadFile(msg.file!)}
                        className={`px-3.5 py-1.5 active:scale-95 text-white text-xs font-medium rounded-lg flex items-center gap-1.5 transition-all shrink-0 shadow-sm cursor-pointer border-0 ${
                          msg.file.fileName?.endsWith('.pdf')
                            ? 'bg-red-600 hover:bg-red-700'
                            : 'bg-indigo-600 hover:bg-indigo-700'
                        }`}
                      >
                        <Download className="w-3.5 h-3.5" />
                        <span>{msg.file.fileName?.endsWith('.pdf') ? 'Tải báo cáo PDF' : 'Tải file'}</span>
                      </button>
                    </div>
                  )}

                  {/* Thinking Status Indicator */}
                  {msg.isThinking && msg.statusMessage && (
                    <div className="flex items-center gap-2 text-xs text-indigo-600 dark:text-indigo-400 font-medium py-1">
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      <span>{msg.statusMessage}</span>
                    </div>
                  )}
                  
                  {/* Documents Found (Chunks) */}
                  {msg.chunks && msg.chunks.length > 0 && (
                    <div className="mt-3 pt-3 border-t border-border/70 space-y-2">
                      <span className="text-[10px] font-semibold text-muted-foreground uppercase tracking-wider flex items-center gap-1">
                        <FileText className="w-3.5 h-3.5 text-primary" /> Tài liệu đối chiếu:
                      </span>
                      {msg.chunks.map((chunk: any, cIdx: number) => {
                        const rawHeadings = chunk.metadata?.citation_headings || chunk.metadata?.citationHeadings;
                        let headingsText = '';
                        if (Array.isArray(rawHeadings) && rawHeadings.length > 0) {
                          headingsText = rawHeadings.join(' > ');
                        } else if (typeof rawHeadings === 'string' && rawHeadings.trim()) {
                          headingsText = rawHeadings.trim();
                        }

                        const pageNum = chunk.pageNumber ?? chunk.metadata?.page_number ?? chunk.metadata?.page ?? chunk.metadata?.page_no;

                        return (
                          <div key={cIdx} className="bg-secondary/30 dark:bg-secondary/10 p-2.5 rounded-xl border border-border/50 text-xs text-foreground/90 shadow-sm hover:border-primary/30 dark:hover:border-primary/50 transition-colors relative overflow-hidden space-y-1.5">
                            <div className="absolute top-0 left-0 w-1 h-full bg-primary/40"></div>
                            
                            {/* Document Title & Page Number */}
                            <div className="flex items-center justify-between gap-2 text-[10px] text-muted-foreground font-medium pl-1 border-b border-border/40 pb-1">
                              <span className="truncate font-semibold text-primary/90 flex items-center gap-1" title={chunk.citation || chunk.documentTitle}>
                                📜 {chunk.documentTitle || chunk.businessCode || `Tài liệu ${cIdx + 1}`}
                              </span>
                              {pageNum != null && pageNum > 0 && (
                                <span className="px-1.5 py-0.5 rounded bg-primary/10 text-primary font-semibold shrink-0">
                                  Trang {pageNum}
                                </span>
                              )}
                            </div>

                            {/* Citation Headings (Trích dẫn Đề mục) */}
                            {headingsText && (
                              <div className="pl-1 text-[10.5px] font-semibold text-indigo-600 dark:text-indigo-400 flex items-start gap-1 leading-snug">
                                <span className="shrink-0">📌 Đề mục:</span>
                                <span className="italic">{headingsText}</span>
                              </div>
                            )}

                            {/* Content */}
                            <p className="font-medium italic leading-relaxed pl-1 text-foreground/90">"{chunk.content}"</p>
                            
                            {/* Similarity Score */}
                            {chunk.score != null && (
                              <div className="mt-1 text-right">
                                <span className="inline-flex items-center px-1.5 py-0.5 rounded-full bg-primary/10 text-primary text-[9px] font-semibold">
                                  Độ khớp: {Math.max(0, Math.min(100, Math.round(chunk.score * 100)))}%
                                </span>
                              </div>
                            )}
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>
              </div>
            ))}

            <div ref={chatEndRef} />
          </div>

          {/* Input Area */}
          <form onSubmit={handleSubmit} className="p-3 bg-card border-t border-border flex items-center gap-2">
            <input
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Nhập yêu cầu hoặc câu hỏi cho Trợ lý..."
              className="flex-1 px-3.5 py-2 border border-border focus:ring-1 focus:ring-primary focus:border-primary outline-none rounded-xl text-sm transition-all text-foreground bg-secondary/30 dark:bg-secondary/10 placeholder:text-muted-foreground/60"
            />
            <button
              type="submit"
              disabled={loading}
              className="p-2 bg-primary hover:bg-primary/90 text-primary-foreground rounded-xl transition-all shadow-md active:scale-95 cursor-pointer disabled:opacity-50 border-0 flex items-center justify-center"
            >
              <Send className="w-4 h-4" />
            </button>
          </form>
        </div>
      )}
    </div>
  );
};
