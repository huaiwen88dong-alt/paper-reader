"""Summarize private experiment records without copying paper text into Git."""
import json
from pathlib import Path
import statistics
import sys


def main():
    source = Path(sys.argv[1])
    rows = json.loads(source.read_text(encoding='utf-8'))
    print('| 组别 | 有答案题 | Hit@1 | Hit@5 | MRR | Recall@5 | 引用结构通过 | 无答案正确标记 |')
    print('|---|---:|---:|---:|---:|---:|---:|---:|')
    for group in ('E0','E1'):
        all_rows = [r for r in rows if r['experiment']==group]
        answerable = [r for r in all_rows if not r['unanswerable']]
        no_answer = [r for r in all_rows if r['unanswerable']]
        count = len(answerable)
        hit1 = sum(r['firstRelevantRank']==1 for r in answerable)
        hit5 = sum(r['firstRelevantRank']>0 for r in answerable)
        mrr = statistics.mean(1/r['firstRelevantRank'] if r['firstRelevantRank'] else 0 for r in answerable)
        recall = statistics.mean(r['recallAt5'] for r in answerable)
        valid = sum(r['validCitationStructure'] for r in all_rows)
        rejected = sum(r.get('answer',{}).get('evidenceStatus')=='INSUFFICIENT' for r in no_answer)
        print(f'| {group} | {count} | {hit1}/{count} | {hit5}/{count} | {mrr:.3f} | {recall:.3f} | {valid}/{len(all_rows)} | {rejected}/{len(no_answer)} |')
    print('\n| 组别 | 平均检索 ms | 平均生成 ms | 输入 tokens | 输出 tokens |')
    print('|---|---:|---:|---:|---:|')
    for group in ('E0','E1'):
        subset = [r for r in rows if r['experiment']==group]
        print(f"| {group} | {statistics.mean(r['retrievalMs'] for r in subset):.1f} | {statistics.mean(r.get('modelMs',0) for r in subset):.1f} | {sum(r.get('inputTokens',0) for r in subset)} | {sum(r.get('outputTokens',0) for r in subset)} |")
    print('\n检索词转换的共享调用不包含在上述 token 数及耗时中。实际费用以供应商账单为准。')
    print('人工回答正确率和引用语义支持率尚未评分。样本集中在摘要，证据锚点需人工复核。')


if __name__ == '__main__':
    main()
