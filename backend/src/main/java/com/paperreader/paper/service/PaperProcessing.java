package com.paperreader.paper.service;

/** C 的单实例执行器消费已提交的 PENDING 状态，启动时也应扫描未完成任务。 */
public interface PaperProcessing {
    // 解析成功后继续索引；仅索引时复用当前版本 chunks，先清理同版本旧点。
    void enqueue(long paperId, int indexVersion, boolean parse);

    // 等待本论文在途操作退出，清理并确认所有版本的点均已删除；失败抛异常。
    void removeVectors(long paperId);
}
