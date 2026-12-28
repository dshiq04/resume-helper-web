"""基础 LangGraph 工作流示例。

当前为不依赖大模型的占位流程（清洗问题 -> 生成占位回答），
用于验证 LangGraph 已正确安装并可运行；后续可把节点替换为大模型 / 检索 / 工具调用节点。
"""

from __future__ import annotations

from functools import lru_cache
from typing import TypedDict

from langgraph.graph import END, START, StateGraph


class BasicGraphState(TypedDict, total=False):
    question: str
    normalized_question: str
    answer: str


def normalize_question(state: BasicGraphState) -> BasicGraphState:
    question = (state.get("question") or "").strip()
    return {"normalized_question": question}


def build_placeholder_answer(state: BasicGraphState) -> BasicGraphState:
    question = state.get("normalized_question", "")
    if not question:
        answer = "请输入需要处理的问题。"
    else:
        answer = f"[jobtrack-aigc 基础工作流] 已收到问题：{question}"
    return {"answer": answer}


@lru_cache(maxsize=1)
def get_basic_graph():
    builder = StateGraph(BasicGraphState)
    builder.add_node("normalize_question", normalize_question)
    builder.add_node("build_placeholder_answer", build_placeholder_answer)
    builder.add_edge(START, "normalize_question")
    builder.add_edge("normalize_question", "build_placeholder_answer")
    builder.add_edge("build_placeholder_answer", END)
    return builder.compile()


def run_basic_graph(question: str) -> BasicGraphState:
    return get_basic_graph().invoke({"question": question})
