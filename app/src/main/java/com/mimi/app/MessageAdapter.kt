package com.mimi.app

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import java.util.UUID

data class Message(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val isUser: Boolean,
    val thinking: String? = null,
)

class MessageAdapter(
    private val messages: List<Message>,
) : RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_message, parent, false)
        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val message = messages[position]
        val context = holder.itemView.context

        holder.container.gravity = if (message.isUser) Gravity.END else Gravity.START
        holder.content.text = message.content.ifBlank { if (message.isUser) "" else "…" }
        holder.content.setBackgroundResource(
            if (message.isUser) R.drawable.bg_user_message else R.drawable.bg_assistant_message,
        )
        holder.content.setTextColor(
            ContextCompat.getColor(
                context,
                if (message.isUser) R.color.white else R.color.text_primary,
            ),
        )

        val showThinking = !message.isUser && !message.thinking.isNullOrBlank()
        holder.thinking.visibility = if (showThinking) View.VISIBLE else View.GONE
        holder.thinking.text = message.thinking
    }

    override fun getItemCount(): Int = messages.size

    class MessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val container = view as LinearLayout
        val content = view.findViewById<TextView>(R.id.msg_content)
        val thinking = view.findViewById<TextView>(R.id.msg_thinking)
    }
}
