// EXPECTED: αfalseé:null:OK
fun box(): String {
    print("α")
    print(false)
    print('é')
    print(":")
    print(null)
    print(":")
    return "OK"
}
