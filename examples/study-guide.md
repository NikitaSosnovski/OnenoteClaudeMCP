# Binary Trees: Study Guide

A binary tree is a tree in which each node has at most two children.

## Useful terms

| Term | Meaning |
| --- | --- |
| Root | The top node |
| Leaf | A node with no children |
| Height | The longest downward path to a leaf |

## Kotlin example

```kotlin
data class Node(
    val value: Int,
    val left: Node? = null,
    val right: Node? = null
)
```

## Practice

1. Draw a tree with five nodes.
2. Label the root and leaves.
3. Write down the preorder traversal.
