import { onMounted, onBeforeUnmount } from 'vue';

/** 区块进入视口时补 .is-in。用 IntersectionObserver，不监听 scroll 事件。 */
export function useReveal(selector = '.reveal') {
  let observer: IntersectionObserver | null = null;

  onMounted(() => {
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      document.querySelectorAll(selector).forEach((el) => el.classList.add('is-in'));
      return;
    }
    observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (!entry.isIntersecting) return;
          entry.target.classList.add('is-in');
          observer?.unobserve(entry.target);
        });
      },
      { rootMargin: '0px 0px -8% 0px', threshold: 0.12 }
    );
    document.querySelectorAll(selector).forEach((el) => observer?.observe(el));
  });

  onBeforeUnmount(() => observer?.disconnect());
}
