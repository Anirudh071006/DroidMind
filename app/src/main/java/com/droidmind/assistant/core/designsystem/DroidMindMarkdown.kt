
package com.droidmind.assistant.core.designsystem

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeFence

@Composable
fun DroidMindMarkdown(
    content: String,
    modifier: Modifier = Modifier
) {

    SelectionContainer {

        Markdown(
            content = content,
            modifier = modifier.fillMaxWidth(),

            components = markdownComponents(

                codeBlock = { block ->

                    MarkdownHighlightedCodeBlock(
                        content = block.content,
                        node = block.node
                    )
                },

                codeFence = { block ->

                    MarkdownHighlightedCodeFence(
                        content = block.content,
                        node = block.node
                    )
                }
            )
        )
    }
}
