package com.asher.haiwu.ai.vo;

import lombok.Data;

/**
 * {@code execute} 的即时回执（API接口文档.md §4.4.2）。
 *
 * <p>响应**立即返回**（网关 10s 超时红线，§1.1），形状固定为
 * {@code {recordId, status:"analyzing", progress:25, pollAfterMs:800}}——客户端拿 {@code pollAfterMs}
 * 的间隔去轮询 {@code GET /api/v1/ai/tongue-record/{recordId}}，直到 {@code status ∈ {analyzed, failed}}。
 *
 * <p><b>为什么返回的是「受理态」而不是最终结果</b>：文档把这条路径定义为异步契约，客户端的第一帧
 * 一定是 {@code analyzing/25}。本工程后端没有任何异步基建（全仓无 {@code @EnableAsync}），
 * 判定实际在请求内同步跑完并落库，因此客户端**第一次轮询**就能看到 {@code analyzed}——
 * 中间态 50/75 不会被观测到，前端的 4 步进度条由它自己的计时器推进（§4.4.1 的 DB 注释即此意）。
 * 这是「契约按异步、实现按同步」的取舍：既不发明一套线程池，也不让调用方等一个假的进度。
 */
@Data
public class AnalysisExecuteVO {

    private Long recordId;
    private String status;
    private Integer progress;
    private Integer pollAfterMs;
}
