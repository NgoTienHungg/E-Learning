import { Pipe, PipeTransform, inject } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';

@Pipe({
  name: 'markdown',
  standalone: true
})
export class MarkdownPipe implements PipeTransform {
  private readonly sanitizer = inject(DomSanitizer);

  transform(value: string | undefined | null): SafeHtml {
    if (!value) return '';

    // 1. Escape HTML
    let text = value
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');

    // 2. Code blocks (```lang\n...\n```)
    text = text.replace(/```([a-zA-Z0-9_-]*)\n([\s\S]*?)```/g, (_match, lang, code) => {
      const langBadge = lang ? `<span class="absolute top-2 right-2 text-xs text-slate-400 font-mono uppercase">${lang}</span>` : '';
      return `<div class="relative my-3 rounded-lg bg-slate-900 p-3 text-slate-100 font-mono text-xs overflow-x-auto shadow-inner border border-slate-800">${langBadge}<pre><code>${code.trim()}</code></pre></div>`;
    });

    // 3. Inline code (`code`)
    text = text.replace(/`([^`]+)`/g, '<code class="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-indigo-600 dark:text-indigo-400 font-mono text-xs font-semibold">$1</code>');

    // 4. Headers
    text = text.replace(/^#### (.*$)/gim, '<h4 class="text-sm font-bold text-slate-800 dark:text-slate-100 mt-2.5 mb-1">$1</h4>');
    text = text.replace(/^### (.*$)/gim, '<h3 class="text-base font-bold text-indigo-900 dark:text-indigo-300 mt-3 mb-1.5">$1</h3>');
    text = text.replace(/^## (.*$)/gim, '<h2 class="text-lg font-bold text-slate-900 dark:text-white mt-4 mb-2">$1</h2>');

    // 5. Bold & Italic
    text = text.replace(/\*\*(.*?)\*\*/g, '<strong class="font-semibold text-slate-900 dark:text-slate-100">$1</strong>');
    text = text.replace(/\*(.*?)\*/g, '<em class="italic">$1</em>');

    // 6. Markdown Links [Title](URL)
    text = text.replace(/\[([^\]]+)\]\(([^)]+)\)/g, (_match, title, url) => {
      if (url.startsWith('/courses/')) {
        return `<a href="${url}" class="inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium bg-indigo-50 text-indigo-700 hover:bg-indigo-100 border border-indigo-200 transition shadow-sm">🎓 ${title} &rarr;</a>`;
      }
      if (url.startsWith('/learn/')) {
        return `<a href="${url}" class="inline-flex items-center gap-1 px-2.5 py-1 rounded-md text-xs font-medium bg-emerald-50 text-emerald-700 hover:bg-emerald-100 border border-emerald-200 transition shadow-sm">▶️ ${title}</a>`;
      }
      return `<a href="${url}" target="_blank" rel="noopener noreferrer" class="text-indigo-600 dark:text-indigo-400 hover:underline inline-flex items-center gap-0.5">${title} ↗</a>`;
    });

    // 7. Auto-detect raw `/courses/{id}` not inside an <a> tag
    text = text.replace(/(?<!href=")(?<!">)\/courses\/([a-zA-Z0-9-]+)/g, '<a href="/courses/$1" class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-xs font-medium bg-indigo-50 text-indigo-700 hover:bg-indigo-100 border border-indigo-200 transition">Xem khóa học ↗</a>');

    // 8. Auto-detect raw `/learn/{id}`
    text = text.replace(/(?<!href=")(?<!">)\/learn\/([a-zA-Z0-9-]+)/g, '<a href="/learn/$1" class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-xs font-medium bg-emerald-50 text-emerald-700 hover:bg-emerald-100 border border-emerald-200 transition">Vào học tiếp ▶</a>');

    // 9. Bullet lists
    text = text.replace(/^\s*[-+*]\s+(.*$)/gim, '<div class="flex items-start gap-2 my-0.5"><span class="text-indigo-500 font-bold">•</span><span>$1</span></div>');

    // 10. Line breaks (preserve paragraph spacing)
    text = text.replace(/\n\n/g, '<div class="h-2"></div>');
    text = text.replace(/\n/g, '<br/>');

    return this.sanitizer.bypassSecurityTrustHtml(text);
  }
}
