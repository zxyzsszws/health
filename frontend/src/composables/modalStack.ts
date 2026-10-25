/**
 * 弹窗层级栈。
 *
 * <p>为什么需要它：确认框可以叠在普通弹窗之上，两个组件都监听 `document` 的 Esc。
 * 如果各自独立处理，一次 Esc 会同时关掉两层。这里维护一个后进先出的栈，
 * 只有栈顶那层响应 Esc 与遮罩点击。
 */
const stack: symbol[] = [];

export function pushModal(id: symbol): void {
  stack.push(id);
}

export function popModal(id: symbol): void {
  const index = stack.lastIndexOf(id);
  if (index >= 0) stack.splice(index, 1);
}

export function isTopModal(id: symbol): boolean {
  return stack[stack.length - 1] === id;
}
