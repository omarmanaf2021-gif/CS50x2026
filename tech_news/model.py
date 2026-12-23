"""A small Naive Bayes model, written from scratch: is a headline major news?

Run `python model.py` to see its cross-validated accuracy.
"""
import csv
import math
import random
import re
from collections import Counter
from pathlib import Path

DATA = Path(__file__).with_name("training_data.csv")
STOP = set("a an the to of in on for and with is are at by its it as from your you "
           "في من على الى عن مع هذا هذه التي الذي ان او".split())


def tokenize(text):
    """Lowercase, unify Arabic letter variants, and drop common prefixes."""
    text = re.sub(r"[\u064b-\u065f\u0640]", "", text.lower())
    text = re.sub("[أإآ]", "ا", text).replace("ى", "ي").replace("ة", "ه")
    words = []
    for word in re.findall(r"[^\W_]+", text):
        word = re.sub(r"^(?:وال|بال|لل|ال)(?=\w{3})", "", word)
        if len(word) > 1 and word not in STOP:
            words.append(word)
    return words


class ImportanceModel:
    def __init__(self, rows):
        self.words = {0: Counter(), 1: Counter()}
        self.docs = Counter()
        for label, title in rows:
            self.docs[label] += 1
            self.words[label].update(set(tokenize(title)))
        self.vocab = set(self.words[0]) | set(self.words[1])

    def predict(self, title):
        """Probability (0 to 1) that the headline is major news."""
        log_odds = math.log(self.docs[1] / self.docs[0])
        for word in set(tokenize(title)) & self.vocab:
            p1 = (self.words[1][word] + 1) / (self.docs[1] + 2)
            p0 = (self.words[0][word] + 1) / (self.docs[0] + 2)
            log_odds += math.log(p1 / p0)
        return 1 / (1 + math.exp(-log_odds))


def load_rows(path=DATA):
    with open(path, encoding="utf-8", newline="") as f:
        return [(int(r["label"]), r["title"]) for r in csv.DictReader(f)]


def cross_validate(rows, folds=5):
    rows = rows[:]
    random.Random(50).shuffle(rows)
    correct = 0
    for i in range(folds):
        model = ImportanceModel([r for j, r in enumerate(rows) if j % folds != i])
        correct += sum((model.predict(t) >= 0.5) == bool(y) for y, t in rows[i::folds])
    return correct / len(rows)


if __name__ == "__main__":
    data = load_rows()
    print(f"{len(data)} headlines, 5-fold accuracy: {cross_validate(data):.0%}")
