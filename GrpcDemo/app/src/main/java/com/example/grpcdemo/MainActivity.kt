package com.example.grpcdemo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.grpc.ManagedChannelBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Headers
import com.google.gson.Gson
import kotlinx.coroutines.flow.buffer


//Cấu hình kết nối (Server Config)
//Dùng 10.0.2.2 để máy ảo Android kết nối với localhost của máy tính Windows
const val SERVER_IP = "10.0.2.2"

//Cấu hình REST (Retrofit)
interface RestApiService {
    @Headers("Cache-Control: no-cache", "Connection: close")
    @GET("/api/products")
    suspend fun getProducts(@Query("count") count: Int): List<ProductResponse>
}
data class ProductResponse(val id: Int, val name: String, val description: String, val price: Float, var stock: Int)

val retrofit: Retrofit = Retrofit.Builder()
    .baseUrl("http://$SERVER_IP:3000") // Cổng của Express.js
    .addConverterFactory(GsonConverterFactory.create())
    .build()
val restClient = retrofit.create(RestApiService::class.java)

//Cấu hình gRPC
val grpcChannel = ManagedChannelBuilder.forAddress(SERVER_IP, 50051) // Cổng của gRPC Node.js
    .usePlaintext() // Tắt SSL để chạy nội bộ
    .maxInboundMessageSize(16 * 1024 * 1024) //Nới rộng kích thước 1 message gửi/nhận lên 16mb
    .build()
val grpcClient = InventoryServiceGrpcKt.InventoryServiceCoroutineStub(grpcChannel)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NetworkDashboard()
                }
            }
        }
    }
}

@Composable
fun NetworkDashboard() {
    val coroutineScope = rememberCoroutineScope()  //Giúp chạy I/O ngầm ko đơ UI
    var requestCount by remember { mutableStateOf("1000") } //Số lượng sản phẩm muốn tải

    //state của bảng so sánh
    var restTime by remember { mutableStateOf(0L) }
    var restSizeKb by remember { mutableStateOf(0.0) }

    var grpcTime by remember { mutableStateOf(0L) }
    var grpcSizeKb by remember { mutableStateOf(0.0) }

    var grpcStreamTime by remember { mutableStateOf(0L) }
    var grpcStreamTtfi by remember { mutableStateOf(0L) }
    var grpcStreamSizeKb by remember { mutableStateOf(0.0) }

    //Danh sách đữ liệu mẫu hiển thị lên UI
    var displayProducts by remember { mutableStateOf((listOf<String>())) }

    Column(modifier = Modifier.safeDrawingPadding().padding(16.dp).fillMaxSize()) {
        Text("I/O & Network Optimization", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        //Khu vực tùy chỉnh số lượng bản ghi cần tải về
        OutlinedTextField(
            value = requestCount,
            onValueChange = { requestCount = it },
            label = { Text("Số lượng bản ghi") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        //Khu vực nút bấm
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
           Button(
               onClick = {
                   coroutineScope.launch {
                       try {
                           val count = requestCount.toIntOrNull() ?: 1000
                           displayProducts = listOf("Đang tải JSON qua REST...")

                           val startTime = System.currentTimeMillis() //Đếm giờ bắt đầu

                           //Gọi mạng trên luồng ngầm (I/0)
                           val response = withContext(Dispatchers.IO) {
                               restClient.getProducts(count)
                           }

                           var endTime = System.currentTimeMillis() //Đếm giờ kết thúc

                           restTime = endTime - startTime

                           //Tính dung lượng JSON Payload (byte ra kb)
                           val jsonString = Gson().toJson(response)
                           restSizeKb = jsonString.toByteArray(Charsets.UTF_8).size / 1024.0


                           //Chỉ lấy 50 dòng đầu tiên ra vẽ lên màn hình  để UI không bị lag
                           displayProducts = response.take(50).map { "REST: ${it.name} - \$${it.price}" }
                       } catch (e: Exception) {
                           displayProducts = listOf("LỖI REST: ${e.message}")
                       }
                   }
               },
               modifier = Modifier.weight(1f),
               colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
           ) {
               Text("REST (JSON)")
           }
            //Nút bấm GRPC
           Button(
               onClick = {
                   coroutineScope.launch {
                       try {
                           val count = requestCount.toIntOrNull() ?: 1000
                           displayProducts = listOf("Đang tải Protobuf qua gRPC...")

                           val requestBody = ProductRequest.newBuilder().setCount(count).build( )

                           val startTime = System.currentTimeMillis()

                           val response = withContext(Dispatchers.IO) {
                               grpcClient.getProducts(requestBody)
                           }

                           val endTime = System.currentTimeMillis()

                           grpcTime = endTime - startTime

                           //Tính dung lượng Protobuf Payload (byte ra kb)
                           grpcSizeKb = response.serializedSize / 1024.0

                           //Lấy danh sách sản phẩm từ mảng productList của gRPC
                           displayProducts = response.productsList.take(50).map { "gRPC: ${it.name} - \$${it.price}" }
                       } catch (e: Exception) {
                           displayProducts = listOf("Lỗi gRPC: ${e.message}")
                       }
                   }
               },
               modifier = Modifier.weight(1f)
           ) {
               Text("gRPC (Protobuf)")
           }
        }

        //Nút grpc streaming
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            /*onClick = {
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        val count = requestCount.toIntOrNull() ?: 1000

                        //Reset trạng thái UI trên Main Thread
                        withContext(Dispatchers.Main) {
                            displayProducts = emptyList()
                            grpcStreamSizeKb = 0.0
                            grpcStreamTtfi = 0L
                            grpcStreamTime = 0L
                        }

                        //Dùng biến cục bộ để tính toán dung lượng ngầm
                        var localSizeKb = 0.0
                        var isFisrtItem = true
                        val accumulatedList = mutableListOf<String>()

                        val requestBody = ProductRequest.newBuilder().setCount(count).build()
                        val startTime = System.currentTimeMillis()

                        //Lắng nghe luồng dữ liệu từ server (dữ liệu chảy về liên tục)
                        grpcClient.getProductsStream(requestBody).buffer().collect { product ->
                            //Lấy khoảnh khắc nhận được bản ghi đầu tiên để tính TTFI
                            if (isFisrtItem) {
                                val ttfi = System.currentTimeMillis() - startTime
                                withContext(Dispatchers.Main) {
                                    grpcStreamTtfi = ttfi
                                }
                                isFisrtItem = false
                            }

                            //Cộng dồn dung lượng vào biến local (tính toán trên luồng I/O)
                            localSizeKb += product.serializedSize / 1024.0
                            //val currentSize = product.serializedSize / 1024.0
                            //grpcStreamSizeKb += grpcStreamSizeKb + currentSize

                            //Cập nhật UI (vẫn giới hạn 50 dòng)
                            if (accumulatedList.size < 50) {
                                grpcStreamSizeKb = localSizeKb
                                accumulatedList.add("Stream: ${product.name} - \$${product.price}")
                                withContext(Dispatchers.Main) {
                                    grpcStreamSizeKb = localSizeKb
                                    displayProducts = accumulatedList.toList()
                                }
                            }
                        }

                        //Chôt thời gian kết thúc và dung lượng khi stream xong 100%
                        val totalTime = System.currentTimeMillis() - startTime
                        withContext(Dispatchers.Main) {
                            grpcStreamSizeKb = localSizeKb
                            grpcStreamTime = totalTime
                        }
                        //grpcStreamSizeKb = localSizeKb
                        //grpcStreamTime = System.currentTimeMillis() - startTime
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            displayProducts = listOf("Lỗi Stream: ${e.message}")
                        }
                    }
                }
            }*/
            onClick = {
                coroutineScope.launch(Dispatchers.IO) { // Bắt đầu toàn bộ tiến trình trên luồng I/O
                    try {
                        val count = requestCount.toIntOrNull() ?: 1000

                        // 1. Dọn dẹp giao diện (Chỉ làm 1 lần trên luồng chính)
                        withContext(Dispatchers.Main) {
                            displayProducts = listOf("Đang tải Protobuf (Stream)...")
                            grpcStreamSizeKb = 0.0
                            grpcStreamTtfi = 0L
                            grpcStreamTime = 0L
                        }

                        // 2. Khởi tạo các biến "Tạm" (Local) hoàn toàn trên luồng I/O
                        var localSizeKb = 0.0
                        var localTtfi = 0L
                        val localAccumulatedList = mutableListOf<String>() // Danh sách tạm không kích hoạt vẽ UI
                        var isFirstItem = true

                        val requestBody = ProductRequest.newBuilder().setCount(count).build()
                        val startTime = System.currentTimeMillis()

                        // 3. Quá trình thu thập (Collect) - 100% chạy trên I/O, KHÔNG nhảy sang Main Thread
                        grpcClient.getProductsStream(requestBody).buffer().collect { product ->
                            // Xác định thời gian chạm bản ghi đầu tiên
                            if (isFirstItem) {
                                localTtfi = System.currentTimeMillis() - startTime
                                isFirstItem = false

                                // (Tùy chọn) Chỉ cập nhật TTFI lên UI ngay lập tức 1 lần duy nhất
                                withContext(Dispatchers.Main) {
                                    grpcStreamTtfi = localTtfi
                                }
                            }

                            // Cộng dồn dung lượng liên tục vào biến tạm (luồng I/O)
                            localSizeKb += product.serializedSize / 1024.0

                            // Chỉ thu thập 50 sản phẩm đầu tiên vào danh sách tạm (luồng I/O)
                            if (localAccumulatedList.size < 50) {
                                localAccumulatedList.add("Stream: ${product.name} - \$${product.price}")
                            }
                        }

                        // 4. CHỐT SỔ: Khi Stream đã kết thúc hoàn toàn (nhận đủ ngàn vạn bản ghi)
                        val totalTime = System.currentTimeMillis() - startTime

                        // Nhảy lên Main Thread đúng 1 LẦN CUỐI CÙNG để cập nhật toàn bộ State UI
                        withContext(Dispatchers.Main) {
                            grpcStreamSizeKb = localSizeKb       // Tổng dung lượng cuối
                            grpcStreamTime = totalTime           // Tổng thời gian cuối
                            displayProducts = localAccumulatedList.toList() // Danh sách 50 item
                        }

                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            displayProducts = listOf("Lỗi Stream: ${e.message}")
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
        ) {
            Text("gRPC (Server Streaming)")
        }

        Spacer(modifier = Modifier.height(16.dp))

        //Khu vực bảng điểm
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Kết quả so sánh:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    //Cột 1: REST
                    Column(modifier = Modifier.weight(1f)) {
                        Text("REST", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        Text("TG: $restTime ms")
                        Text(String.format("%.2f KB", restSizeKb))
                    }
                    //Cột 2: gRPC
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("gRPC", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("TG: $grpcTime ms")
                        Text(String.format("%.2f KB", grpcSizeKb))
                    }
                    //Cột 3: gRPC Streaming
                    Column(modifier = Modifier.weight(1.2f), horizontalAlignment = Alignment.End) {
                        Text("gRPC (Stream)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        Text("TTFI: $grpcStreamTtfi ms")
                        Text("Xong: $grpcStreamTime ms")
                        Text(String.format("%.2f KB", grpcStreamSizeKb))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        //Khu vực danh sách cuộn hiển thị dữ liệu chứng minh (hiển thin max 50 cái)

        Text("Dữ liệu trích xuất:", fontWeight = FontWeight.SemiBold)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(displayProducts) { product ->
                Text(
                    text = product,
                    modifier = Modifier.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }

}