import { reactive } from 'vue';

/**
 * 全局二次确认。
 *
 * <p>替代散落各处的 `window.confirm`：原生 confirm 是浏览器默认样式、不能显示富文本，
 * 也没法把「这笔订单已经付了多少钱」这类关键信息一并呈现。调用方 `await confirmAction({...})`
 * 拿到布尔值，与原来的同步写法保持同样的控制流。
 *
 * <p>只允许一层：新请求会以 `false` 结束上一条，避免旧 Promise 永远悬着。
 */
export interface ConfirmOptions {
  title: string;
  body?: string;
  /** 需要强调的补充信息，如订单号、金额 */
  detail?: string;
  confirmText?: string;
  cancelText?: string;
  /** 危险动作：确认按钮使用交易色 */
  danger?: boolean;
}

interface ConfirmState extends ConfirmOptions {
  open: boolean;
  resolve: ((value: boolean) => void) | null;
}

const state = reactive<ConfirmState>({
  open: false,
  title: '',
  body: '',
  detail: '',
  confirmText: '确认',
  cancelText: '取消',
  danger: false,
  resolve: null,
});

export function confirmAction(options: ConfirmOptions | string): Promise<boolean> {
  const next: ConfirmOptions = typeof options === 'string' ? { title: options } : options;
  state.resolve?.(false);
  return new Promise<boolean>((resolve) => {
    Object.assign(state, {
      title: next.title,
      body: next.body ?? '',
      detail: next.detail ?? '',
      confirmText: next.confirmText ?? '确认',
      cancelText: next.cancelText ?? '取消',
      danger: next.danger ?? false,
      open: true,
      resolve,
    });
  });
}

export function useConfirmState(): ConfirmState {
  return state;
}

/** 由 `ConfirmHost` 调用：关闭并把结果交回调用方。 */
export function settleConfirm(value: boolean): void {
  const resolver = state.resolve;
  state.open = false;
  state.resolve = null;
  resolver?.(value);
}
