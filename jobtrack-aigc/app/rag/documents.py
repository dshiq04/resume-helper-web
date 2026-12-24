"""文档解析：支持 PDF / DOCX / Excel / CSV / TXT / Markdown。

使用 langchain-community 的 PyPDFLoader、Docx2txtLoader、CSVLoader、TextLoader，
Excel 使用 pandas + openpyxl 解析（每个 sheet 作为一个 Document）。
"""

from __future__ import annotations

from pathlib import Path

from langchain_community.document_loaders import (
    CSVLoader,
    Docx2txtLoader,
    PyPDFLoader,
    TextLoader,
)
from langchain_core.documents import Document
from pandas import read_excel

SUPPORTED_SUFFIXES = {".pdf", ".docx", ".xlsx", ".xls", ".csv", ".txt", ".md"}


def load_excel(path: Path) -> list[Document]:
    sheets = read_excel(path, sheet_name=None, engine="openpyxl")
    documents: list[Document] = []
    for sheet_name, frame in sheets.items():
        content = frame.to_csv(index=False)
        documents.append(
            Document(
                page_content=content,
                metadata={"source": str(path), "sheet": str(sheet_name)},
            )
        )
    return documents


def load_documents(path: str | Path, *, encoding: str = "utf-8") -> list[Document]:
    file_path = Path(path)
    if not file_path.exists():
        raise FileNotFoundError(f"文件不存在：{file_path}")

    suffix = file_path.suffix.lower()
    if suffix not in SUPPORTED_SUFFIXES:
        raise ValueError(f"不支持的文件类型：{suffix}，支持：{sorted(SUPPORTED_SUFFIXES)}")

    if suffix == ".pdf":
        return PyPDFLoader(str(file_path)).load()
    if suffix == ".docx":
        return Docx2txtLoader(str(file_path)).load()
    if suffix in {".xlsx", ".xls"}:
        return load_excel(file_path)
    if suffix == ".csv":
        return CSVLoader(str(file_path), encoding=encoding).load()
    return TextLoader(str(file_path), encoding=encoding).load()
