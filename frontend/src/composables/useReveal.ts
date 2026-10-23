import { onMounted, onBeforeUnmount } from 'vue';

/**
 * 区块进入视口时补 `.is-in`。用 IntersectionObserver，不监听 scroll 事件。
 *
 * 同时挂一个 MutationObserver：本项目大部分页面是「先渲染骨架、异步拿到数据后才挂载正文」，
 * 挂载时还不存在的 `.reveal` 节点不会被首次 `querySelectorAll` 看到，会一直停在
 * `opacity: 0`（正文整块看不见）。所以后插入的节点也要补观察。
 */
export function useReveal(selector = '.reveal') {
  let io: IntersectionObserver | null = null;
  let mo: MutationObserver | null = null;

  const reduced = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function observe(el: Element) {
    if (!(el instanceof HTMLElement) || el.classList.contains('is-in')) return;
    io?.observe(el);
  }

  function scan(root: ParentNode) {
    root.querySelectorAll(selector).forEach(observe);
  }

  onMounted(() => {
    if (reduced()) {
      document.querySelectorAll(selector).forEach((el) => el.classList.add('is-in'));
      return;
    }
    io = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (!entry.isIntersecting) return;
          entry.target.classList.add('is-in');
          io?.unobserve(entry.target);
        });
      },
      { rootMargin: '0px 0px -8% 0px', threshold: 0.12 }
    );
    scan(document);

    mo = new MutationObserver((records) => {
      for (const record of records) {
        record.addedNodes.forEach((node) => {
          if (!(node instanceof HTMLElement)) return;
          if (node.matches(selector)) observe(node);
          scan(node);
        });
      }
    });
    mo.observe(document.body, { childList: true, subtree: true });
  });

  onBeforeUnmount(() => {
    io?.disconnect();
    mo?.disconnect();
    io = null;
    mo = null;
  });
}
