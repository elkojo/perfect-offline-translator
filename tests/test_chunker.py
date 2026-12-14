"""Unit tests for semantic chunking, code-block preservation, and sliding context."""

import unittest

from offlinetranslator.chunker import chunk_text, extract_context_tail, split_preserving_code_blocks


class TestChunker(unittest.TestCase):
    def test_preserves_fenced_code_blocks(self):
        md = (
            "Úvodný odsek na preklad.\n\n"
            "```python\ndef hello():\n    return 'world'\n```\n\n"
            "Záverečný odsek na preklad."
        )
        segs = split_preserving_code_blocks(md)
        self.assertEqual(len(segs), 3)
        self.assertEqual(segs[0].kind, "text")
        self.assertEqual(segs[1].kind, "passthrough")
        self.assertIn("def hello():", segs[1].content)
        self.assertEqual(segs[2].kind, "text")

    def test_chunks_long_multi_paragraph_text(self):
        p1 = "Prvý odsek má nejaký obsah. " * 25
        p2 = "Druhý odsek pokračuje v téme. " * 25
        p3 = "Tretí odsek uzatvára dokument. " * 25
        full = f"{p1}\n\n{p2}\n\n{p3}"
        segs = chunk_text(full, max_chars=900)
        text_segs = [s for s in segs if s.kind == "text"]
        self.assertGreaterEqual(len(text_segs), 3)
        # Reconstructing segments + separators should equal original text exactly
        rebuilt = "".join(s.content + s.separator_after for s in segs)
        self.assertEqual(rebuilt, full)

    def test_context_tail_extracts_last_sentences(self):
        text = "First sentence is old. Second sentence adds detail. Third sentence is right before the split."
        tail = extract_context_tail(text, max_chars=70)
        self.assertIn("Third sentence", tail)
        self.assertLessEqual(len(tail), 70)


if __name__ == "__main__":
    unittest.main()
