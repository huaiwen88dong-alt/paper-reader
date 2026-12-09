const entries = [
  {
    id: '101', arxiv: '2203.02155v1', size: 1797405, pageCount: 68, publicationYear: 2022,
    title: 'Training language models to follow instructions with human feedback',
    authors: 'Long Ouyang et al.',
    keywords: 'InstructGPT, SFT, RLHF, PPO',
    summary: '研究先用人工示范对 GPT-3 做监督微调，再用人工排序训练奖励模型，并通过强化学习优化指令遵循能力。',
    pageNo: 1, excerpt: 'reinforcement learning from human feedback',
  },
  {
    id: '102', arxiv: '2212.10560v1', size: 2035036, pageCount: 19, publicationYear: 2022,
    title: 'Self-Instruct: Aligning Language Models with Self-Generated Instructions',
    authors: 'Yizhong Wang et al.',
    keywords: 'Self-Instruct, SFT, instruction tuning',
    summary: '研究从少量人工种子任务开始，让语言模型生成指令和实例，过滤相似或低质量样本后用于指令微调。',
    pageNo: 2, excerpt: 'filtering low-quality or similar generations',
  },
  {
    id: '103', arxiv: '2305.18290v1', size: 1286755, pageCount: 26, publicationYear: 2023,
    title: 'Direct Preference Optimization: Your Language Model is Secretly a Reward Model',
    authors: 'Rafael Rafailov et al.',
    keywords: 'DPO, RLHF, preference optimization',
    summary: 'DPO 将带约束的奖励最大化问题改写为基于人类偏好的分类目标，直接训练策略。',
    pageNo: 2, excerpt: 'without an explicit reward function or RL',
  },
  {
    id: '104', arxiv: '2402.03300v1', size: 1843099, pageCount: 30, publicationYear: 2024,
    title: 'DeepSeekMath: Pushing the Limits of Mathematical Reasoning in Open Language Models',
    authors: 'Zhihong Shao et al.',
    keywords: 'DeepSeekMath, GRPO, PPO, mathematical reasoning',
    summary: '研究使用大规模数学语料继续预训练，并引入 GRPO 来优化数学推理能力和减少 PPO 的内存开销。',
    pageNo: 1, excerpt: 'Group Relative Policy Optimization (GRPO)',
  },
  {
    id: '105', arxiv: '2501.12948v1', size: 1312189, pageCount: 22, publicationYear: 2025,
    title: 'DeepSeek-R1: Incentivizing Reasoning Capability in LLMs via Reinforcement Learning',
    authors: 'DeepSeek-AI',
    keywords: 'DeepSeek-R1, GRPO, reinforcement learning',
    summary: '论文对比了直接进行大规模强化学习的 R1-Zero 与引入冷启动数据和多阶段训练的 R1。',
    pageNo: 1, excerpt: 'multi-stage training and cold-start data before RL',
  },
  {
    id: '106', arxiv: '1706.03762v1', size: 2128686, pageCount: 15, publicationYear: 2017,
    title: 'Attention Is All You Need',
    authors: 'Ashish Vaswani et al.',
    keywords: 'Transformer, self-attention, multi-head attention',
    summary: '论文提出 Transformer，用注意力在输入和输出之间建立依赖，并提高训练过程的并行性。',
    pageNo: 2, excerpt: 'relying entirely on an attention mechanism',
  },
]

export const demoRecentIds = ['106', '101', '103']
export const catalog = new Map(entries.map((item) => [item.id, item]))
