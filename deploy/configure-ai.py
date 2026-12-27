"""Configure the local chat provider without putting a key in shell history or Git."""
import getpass
import json
import os
from pathlib import Path


def main():
    target = Path(os.environ['LOCALAPPDATA']) / 'PaperReaderDev' / 'ai.json'
    target.parent.mkdir(parents=True, exist_ok=True)
    key = getpass.getpass('DeepSeek API key (hidden): ').strip()
    if not key:
        raise ValueError('A nonempty key is required')
    model = input('Chat model [deepseek-flash]: ').strip() or 'deepseek-flash'
    target.write_text(json.dumps({'AI_API_KEY':key,'AI_BASE_URL':'https://api.deepseek.com','AI_CHAT_MODEL':model}),encoding='utf-8')
    print('Saved local configuration outside the repository. Run setup-rag.py, then local.py --build.')


if __name__ == '__main__':
    main()
