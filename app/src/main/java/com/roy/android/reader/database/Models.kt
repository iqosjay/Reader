package com.roy.android.reader.database

data class Book(
  val id: String,
  val name: String,
  val title: String,
  val author: String,
  val encoding: String,
  val count: Int,
  val pattern: String = "",
  val category: String = "",
  val archived: Boolean = false,
  val chapter: Int = 0,
  val position: Int = 0,
  val progress: Int = 0,
  val updated: Long = 0,
  val added: Long = System.currentTimeMillis(),
  val coverRevision: Long = 0
)

data class Mark(
  val id: String,
  val book: String,
  val chapter: Int,
  val start: Int,
  val end: Int,
  val excerpt: String,
  val note: String,
  val color: Int,
  val created: Long = System.currentTimeMillis()
)

data class Daily(val day: String, val seconds: Long = 0, val characters: Long = 0)
