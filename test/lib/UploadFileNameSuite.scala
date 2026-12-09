package lib

class UploadFileNameSuite extends munit.FunSuite {
  test("reduces paths to their basename") {
    assertEquals(UploadFileName.sanitise("../../etc/x"), Right("x"))
    assertEquals(UploadFileName.sanitise("a/b.txt"), Right("b.txt"))
    assertEquals(UploadFileName.sanitise("..\\x"), Right("x"))
  }

  test("rejects empty, dot and dot-dot names") {
    Seq("", ".", "..", "foo/..", "foo/", "foo\\.").foreach { name =>
      assert(UploadFileName.sanitise(name).isLeft, name)
    }
  }

  test("rejects control characters and overlong names") {
    assert(UploadFileName.sanitise("a\u0000b.txt").isLeft)
    assert(UploadFileName.sanitise("a\nb.txt").isLeft)
    assert(UploadFileName.sanitise("a" * 256).isLeft)
    assertEquals(UploadFileName.sanitise("a" * 255), Right("a" * 255))
  }

  test("replaces spaces with underscores") {
    assertEquals(UploadFileName.sanitise("my file.png"), Right("my_file.png"))
  }
}
