cmake_minimum_required(VERSION 3.22.1)
project(reader LANGUAGES C CXX)

option(LOGCAT_ENABLED "Enable Java and native Logcat output in Debug builds" ON)

# All Reader native features belong to this one shared target.
add_library(reader SHARED
  jni_direct.cpp
  jni_logger.cpp
  jni_sqlite.cpp
  jni_transfer.cpp
  common/logger.cpp
  event/channel.cpp
  event/epoll.cpp
  event/event_looper.cpp
  transfer/direct_transfer.cpp
  transfer/http_request.cpp
  transfer/transfer_server.cpp
  third_party/sqlite/sqlite3.c
)
target_compile_features(reader PRIVATE cxx_std_17)
target_include_directories(reader PRIVATE third_party/sqlite)
if(LOGCAT_ENABLED)
  target_compile_definitions(reader PRIVATE $<$<CONFIG:Debug>:LOGCAT_ENABLED>)
endif()
target_compile_definitions(reader PRIVATE
  SQLITE_THREADSAFE=1
  SQLITE_OMIT_LOAD_EXTENSION=1
  SQLITE_DEFAULT_FOREIGN_KEYS=1
  SQLITE_DQS=0
)
set_target_properties(reader PROPERTIES C_VISIBILITY_PRESET hidden CXX_VISIBILITY_PRESET hidden)
target_link_libraries(reader PRIVATE android log m)
