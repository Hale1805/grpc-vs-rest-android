const grpc = require('@grpc/grpc-js');
const protoLoader = require('@grpc/proto-loader');
const path = require('path');
const express = require('express');
const { faker } = require('@faker-js/faker');

// 1. Trỏ đường dẫn tới bản hợp đồng .proto
const PROTO_PATH = path.join(__dirname, 'protos', 'inventory.proto');

// 2. Dùng "kính lúp" đọc và cấu hình file .proto
const packageDefinition = protoLoader.loadSync(PROTO_PATH, {
    keepCase: true,
    longs: String,
    enums: String,
    defaults: true,
    oneofs: true
});

// 3. Nạp bộ định nghĩa đã đọc vào gRPC
// Lưu ý: Tên biến ở đây tùy thuộc vào tên 'package' bạn định nghĩa trong file .proto
const protoDescriptor = grpc.loadPackageDefinition(packageDefinition);
const inventoryPackage = protoDescriptor.inventory;

//4. Hàm sinh danh sách sản phẩm động
function generateProducts(count) {
    const products = [];
    for (let i = 1; i <= count; i++) { // Bắt đầu id từ 1
        products.push({
            id: i, // Ép id thành số nguyên
            name: faker.commerce.productName(),
            description: faker.commerce.productDescription(),
            price: parseFloat(faker.commerce.price()),
            stock: faker.number.int({ min: 0, max: 100 })
        });
    }
    return products;
}

// 5. Khởi tạo máy chủ gRPC
const server = new grpc.Server();

// 6. Gắn service và hàm GetProducts vào server
server.addService(inventoryPackage.InventoryService.service, {
    GetProducts: (call, callback) => {
        // Lấy tham số 'count' từ ứng dụng Android gửi lên
        const requestCount = call.request.count || 1000; 
        
        // Gọi hàm sinh dữ liệu
        const productsList = generateProducts(requestCount);
        
        // Trả danh sách sản phẩm về cho Android
        callback(null, { products: productsList });
    },
    GetProductsStream: async (call) => {
        const requestCount = call.request.count || 1000;

        for (let i = 1; i <= requestCount; i++) {
            const product = {
                id: i,
                name: faker.commerce.productName(),
                description: faker.commerce.productDescription(),
                price: parseFloat(faker.commerce.price()),
                stock: faker.number.int({ min: 0, max: 100 })
            };

            //Gửi ngay lập tức bản ghi về cho Android
            call.write(product);

            //await new Promise(resolve => setTimeout(resolve, 2));
        }

        //Kết thúc luồng stream
        call.end();
    }
});

// 7. Khởi động máy chủ ở cổng 50051 (Cổng mặc định quốc dân của gRPC)
const PORT = '0.0.0.0:50051';
server.bindAsync(PORT, grpc.ServerCredentials.createInsecure(), (error, port) => {
    if (error) {
        console.error("Lỗi khởi động server:", error);
        return;
    }
    console.log(`gRPC Server đang chạy tại cổng ${port}`);
});

//8. Cấu hình REST API bằng Express
const app = express();
app.disable('etag');
const REST_PORT = 3000;
app.get('/api/products', (req, res) => {
    // Lấy tham số '?count=' trên đường dẫn URL do Retrofit ghép vào
    // Parse sang dạng số, nếu lỗi hoặc không có thì mặc định là 1000
    const requestCount = parseInt(req.query.count) || 1000;

    // Vẫn gọi chung một hàm sinh dữ liệu như gRPC
    const productsList = generateProducts(requestCount);

    // Đóng gói mảng JSON và trả về
    res.json(productsList);
 });

app.listen(REST_PORT, () => {
    console.log(`REST Server đang chạy tại cổng ${REST_PORT}`);
});